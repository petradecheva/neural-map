package com.neuralmap.backend.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.PageText;

import tools.jackson.databind.json.JsonMapper;

class RelationshipExtractionServiceTest {

    private final List<PageText> pages = List.of(
            new PageText(1, "A stack is a simple data structure. A queue is another data structure.", false),
            new PageText(2, "Hashing maps keys to buckets.", false));

    private final List<TextChunk> chunks = List.of(
            new TextChunk(1, 1, "A stack is a simple data structure. A queue is another data structure."),
            new TextChunk(2, 2, "Hashing maps keys to buckets."));

    private final List<Concept> concepts = List.of(
            new Concept("stack", "Stack", "LIFO list.", ConceptCategory.DATA_STRUCTURE, null, 1, 1),
            new Concept("data-structure", "Data Structure", "Way to store data.", ConceptCategory.DEFINITION, null, 1, 1),
            new Concept("queue", "Queue", "FIFO list.", ConceptCategory.DATA_STRUCTURE, null, 1, 1),
            new Concept("hashing", "Hashing", "Maps keys.", ConceptCategory.METHOD, null, 2, 2));

    // ---- a fake AiClient: returns the prepared answers one by one and remembers the prompts

    private final Deque<Object> answers = new ArrayDeque<>();
    private final List<String> prompts = new ArrayList<>();

    private final AiClient fakeAi = (prompt, schema) -> {
        prompts.add(prompt);
        Object next = answers.removeFirst();
        if (next instanceof RuntimeException e) {
            throw e;
        }
        return (String) next;
    };

    private final RelationshipExtractionService service = new RelationshipExtractionService(
            fakeAi, new RelationshipPrompt(), new RelationshipValidator(), JsonMapper.builder().build());

    private static String relationship(String source, String target, String type, String evidence) {
        return """
                {"source": "%s", "target": "%s", "type": "%s", "explanation": "Explained.", "evidence": "%s"}
                """.formatted(source, target, type, evidence);
    }

    private static String answer(String... relationships) {
        return "{\"relationships\": [" + String.join(",", relationships) + "]}";
    }

    private List<Relationship> extract() {
        return service.extract(chunks, pages, concepts, ProgressListener.NONE);
    }

    @Test
    void validRelationshipsAreReturnedAndInvalidOnesDropped() {
        answers.add(answer(
                relationship("stack", "data-structure", "is_a", "A stack is a simple data structure"),
                relationship("stack", "hashing", "uses", "not in this chunk"),   // hashing is not in chunk 1
                relationship("queue", "queue", "related_to", "x")));              // to itself

        List<Relationship> result = extract();

        assertEquals(1, result.size());
        assertEquals("stack--is_a--data-structure", result.get(0).id());
        assertEquals("A stack is a simple data structure", result.get(0).evidence());
    }

    @Test
    void chunkWithLessThanTwoConceptsIsNotSentToTheModel() {
        answers.add(answer()); // only chunk 1 has 2+ concepts; chunk 2 only has "hashing"

        extract();

        assertEquals(1, prompts.size());
        assertTrue(prompts.get(0).contains("Text from pages 1 to 1"));
    }

    @Test
    void conceptsOfTheChunkAreFoundByPageOrByName() {
        // "data-structure" comes from page 5, but its name appears in the chunk text
        List<Concept> mixed = List.of(
                new Concept("stack", "Stack", "d", ConceptCategory.DATA_STRUCTURE, null, 1, 1),
                new Concept("data-structure", "Data Structure", "d", ConceptCategory.DEFINITION, null, 5, 5),
                new Concept("tree", "Tree", "d", ConceptCategory.DATA_STRUCTURE, null, 7, 7));

        List<Concept> inChunk = RelationshipExtractionService.conceptsIn(chunks.get(0), mixed);

        assertEquals(List.of("stack", "data-structure"), inChunk.stream().map(Concept::id).toList());
    }

    @Test
    void brokenJsonSkipsTheChunk() {
        answers.add("{ not json");

        assertEquals(List.of(), extract());
    }

    @Test
    void missingListGivesNoRelationships() {
        answers.add("{}");

        assertEquals(List.of(), extract());
    }

    @Test
    void duplicatesAreMergedAndVerifiedEvidenceWins() {
        answers.add(answer(
                relationship("queue", "stack", "related_to", "made up quote here"),
                relationship("stack", "queue", "related_to", "A queue is another data structure")));

        List<Relationship> result = extract();

        assertEquals(1, result.size());
        assertEquals("A queue is another data structure", result.get(0).evidence());
    }

    @Test
    void sameTypeInTheOppositeDirectionIsDropped() {
        answers.add(answer(
                relationship("stack", "data-structure", "part_of", "x"),
                relationship("data-structure", "stack", "part_of", "x"),   // contradicts the first
                relationship("data-structure", "stack", "depends_on", "x"))); // other type: kept

        List<String> ids = extract().stream().map(Relationship::id).toList();

        assertEquals(List.of("stack--part_of--data-structure", "data-structure--depends_on--stack"), ids);
    }

    @Test
    void aiFailureStopsTheRun() {
        AiException down = new AiException("The AI model is not available.", null);
        answers.add(down);

        assertSame(down, assertThrows(AiException.class, this::extract));
    }

    @Test
    void progressIsReportedForEveryChunkIncludingSkippedOnes() {
        answers.add(answer());
        List<String> reports = new ArrayList<>();

        service.extract(chunks, pages, concepts, (done, total) -> reports.add(done + "/" + total));

        assertEquals(List.of("1/2", "2/2"), reports);
    }
}
