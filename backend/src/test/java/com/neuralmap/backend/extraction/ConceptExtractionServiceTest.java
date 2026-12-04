package com.neuralmap.backend.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.PageText;

import tools.jackson.databind.json.JsonMapper;

class ConceptExtractionServiceTest {

    private final List<PageText> pages = List.of(
            new PageText(1, "Atomicity: if an error occurs during the execution of the transaction, all operations are rolled back.", false),
            new PageText(2, "Isolation: Concurrently executed transactions do not influence each other.", false));

    private final List<TextChunk> chunks = List.of(
            new TextChunk(1, 1, "chunk one"),
            new TextChunk(2, 2, "chunk two"));

    // ---- a fake AiClient: returns the prepared answers one by one, and remembers the prompts it got

    private final Deque<Object> answers = new ArrayDeque<>();
    private final List<String> prompts = new ArrayList<>();
    private final List<Map<String, Object>> schemas = new ArrayList<>();

    private final AiClient fakeAi = (prompt, schema) -> {
        prompts.add(prompt);
        schemas.add(schema);
        Object next = answers.removeFirst();
        if (next instanceof RuntimeException e) {
            throw e; // simulate Ollama being down
        }
        return (String) next;
    };

    private final ConceptPrompt conceptPrompt = new ConceptPrompt();

    private final ConceptExtractionService service = new ConceptExtractionService(
            fakeAi, conceptPrompt, new ConceptValidator(), JsonMapper.builder().build());

    private static String concept(String name, String category, String evidence) {
        return """
                {"name": "%s", "definition": "A short definition.", "category": "%s", "evidence": "%s"}
                """.formatted(name, category, evidence);
    }

    private static String answer(String... concepts) {
        return "{\"concepts\": [" + String.join(",", concepts) + "]}";
    }

    // ---- tests

    @Test
    void conceptsFromAllChunksAreReturnedInDocumentOrder() {
        answers.add(answer(concept("Atomicity", "principle", "all operations are rolled back")));
        answers.add(answer(concept("Isolation", "principle", "Concurrently executed transactions do not influence each other.")));

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(2, result.size());
        assertEquals("atomicity", result.get(0).id());
        assertEquals(1, result.get(0).startPage());
        assertEquals("all operations are rolled back", result.get(0).evidence());
        assertEquals("isolation", result.get(1).id());
        assertEquals(2, result.get(1).startPage());
    }

    @Test
    void eachChunkGetsItsOwnPromptAndTheSchema() {
        answers.add(answer());
        answers.add(answer());

        service.extract(chunks, pages);

        assertEquals(2, prompts.size());
        assertTrue(prompts.get(0).contains("chunk one"));
        assertTrue(prompts.get(1).contains("chunk two"));
        assertSame(conceptPrompt.schema(), schemas.get(0));
    }

    @Test
    void chunkWithBrokenJsonIsSkippedAndTheOthersStillWork() {
        answers.add("{\"concepts\": [ {\"name\": \"Atomic");   // cut off in the middle
        answers.add(answer(concept("Isolation", "principle", "Concurrently executed transactions do not influence each other.")));

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(1, result.size());
        assertEquals("isolation", result.get(0).id());
    }

    @Test
    void emptyOrNullConceptListsGiveNoConcepts() {
        answers.add("{\"concepts\": null}");
        answers.add("{}");

        assertTrue(service.extract(chunks, pages).isEmpty());
    }

    @Test
    void extraFieldsInTheJsonAreIgnored() {
        answers.add("{\"concepts\": [{\"name\": \"Atomicity\", \"definition\": \"Def.\", \"category\": \"principle\","
                + " \"evidence\": \"all operations are rolled back\", \"detail\": \"extra\"}], \"note\": \"extra\"}");
        answers.add(answer());

        assertEquals(1, service.extract(chunks, pages).size());
    }

    @Test
    void invalidConceptsAreDroppedAndValidOnesKept() {
        answers.add("{\"concepts\": [{\"definition\": \"No name.\", \"category\": \"term\", \"evidence\": \"x\"}, null, "
                + concept("Atomicity", "principle", "all operations are rolled back") + "]}");
        answers.add(answer());

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(1, result.size());
        assertEquals("atomicity", result.get(0).id());
    }

    @Test
    void duplicateWithoutEvidenceIsReplacedByOneWithEvidence() {
        // chunk 1: quote is invented -> no evidence; chunk 2: same concept (different case) with a real quote
        answers.add(answer(concept("Isolation", "principle", "Transactions are kept apart from each other.")));
        answers.add(answer(concept("isolation", "principle", "Concurrently executed transactions do not influence each other.")));

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(1, result.size());
        Concept isolation = result.get(0);
        assertEquals("Concurrently executed transactions do not influence each other.", isolation.evidence());
        assertEquals(2, isolation.startPage());
        assertEquals(2, isolation.endPage());
    }

    @Test
    void duplicateIsIgnoredWhenTheFirstAlreadyHasEvidence() {
        answers.add(answer(concept("Atomicity", "principle", "all operations are rolled back")));
        answers.add(answer(concept("ATOMICITY", "definition", "something that is not in the text at all")));

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(1, result.size());
        assertEquals("Atomicity", result.get(0).name());
        assertEquals(ConceptCategory.PRINCIPLE, result.get(0).category());
        assertEquals(1, result.get(0).startPage());
    }

    @Test
    void duplicateWithoutEvidenceKeepsTheFirstCopy() {
        answers.add(answer(concept("Atomicity", "principle", "invented quote number one here")));
        answers.add(answer(concept("Atomicity", "definition", "invented quote number two here")));

        List<Concept> result = service.extract(chunks, pages);

        assertEquals(1, result.size());
        assertNull(result.get(0).evidence());
        assertEquals(ConceptCategory.PRINCIPLE, result.get(0).category());
    }

    @Test
    void aiFailureStopsTheWholeRun() {
        answers.add(answer(concept("Atomicity", "principle", "all operations are rolled back")));
        answers.add(new AiException("The AI model is not available.", null));

        assertThrows(AiException.class, () -> service.extract(chunks, pages));
    }

    @Test
    void progressIsReportedAfterEveryChunkIncludingSkippedOnes() {
        answers.add("not json at all");   // skipped chunk still counts as done
        answers.add(answer());
        List<String> reports = new ArrayList<>();

        service.extract(chunks, pages, (done, total) -> reports.add(done + "/" + total));

        assertEquals(List.of("1/2", "2/2"), reports);
    }

    @Test
    void noProgressAfterAnAiFailure() {
        answers.add(answer());
        answers.add(new AiException("The AI model is not available.", null));
        List<String> reports = new ArrayList<>();

        assertThrows(AiException.class,
                () -> service.extract(chunks, pages, (done, total) -> reports.add(done + "/" + total)));
        assertEquals(List.of("1/2"), reports);
    }

    @Test
    void noChunksMeansNoCallsAndNoConcepts() {
        assertTrue(service.extract(List.of(), pages).isEmpty());
        assertTrue(prompts.isEmpty());
    }
}
