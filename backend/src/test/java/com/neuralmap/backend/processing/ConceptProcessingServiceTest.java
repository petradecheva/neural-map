package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentUploadedEvent;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.extraction.ChunkingService;
import com.neuralmap.backend.extraction.ConceptExtractionService;
import com.neuralmap.backend.extraction.ConceptPrompt;
import com.neuralmap.backend.extraction.ConceptValidator;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.RelationshipExtractionService;
import com.neuralmap.backend.extraction.RelationshipPrompt;
import com.neuralmap.backend.extraction.RelationshipType;
import com.neuralmap.backend.extraction.RelationshipValidator;

import tools.jackson.databind.json.JsonMapper;

class ConceptProcessingServiceTest {

    // The fake AI tells the two passes apart by the start of the prompt.
    private static final String TWO_CONCEPTS = """
            {"concepts": [
              {"name": "Atomicity", "definition": "All or nothing.", "category": "principle",
               "evidence": "all operations are rolled back"},
              {"name": "Transaction", "definition": "A unit of work.", "category": "definition",
               "evidence": "the execution of the transaction"}]}
            """;
    private static final String ONE_RELATIONSHIP = """
            {"relationships": [{"source": "atomicity", "target": "transaction", "type": "part_of",
              "explanation": "Atomicity is a property of a transaction.",
              "evidence": "Atomicity: if an error occurs during the execution of the transaction"}]}
            """;

    private static String answer(String prompt) {
        return prompt.startsWith("You find the relationships") ? ONE_RELATIONSHIP : TWO_CONCEPTS;
    }

    private static final String ONE_CONCEPT = """
            {"concepts": [{"name": "Atomicity", "definition": "All or nothing.", "category": "principle",
                           "evidence": "all operations are rolled back"}]}
            """;

    private final ProcessingTracker tracker = new ProcessingTracker();
    @TempDir
    static Path tempDir;

    private final GraphStore store = new GraphStore(tempDir.toString(), JsonMapper.builder().build());

    private final Document document = new Document(UUID.randomUUID(), "notes.pdf", 100, List.of(
            new PageText(1, "Atomicity: if an error occurs during the execution of the transaction, all operations are rolled back.", false)));

    // Jobs given to this "executor" are only collected; the test decides when to run them.
    private final List<Runnable> waitingJobs = new ArrayList<>();

    private ConceptProcessingService service(AiClient ai, Executor executor) {
        ConceptExtractionService extraction = new ConceptExtractionService(
                ai, new ConceptPrompt(), new ConceptValidator(), JsonMapper.builder().build());
        RelationshipExtractionService relationships = new RelationshipExtractionService(
                ai, new RelationshipPrompt(), new RelationshipValidator(), JsonMapper.builder().build());
        return new ConceptProcessingService(new ChunkingService(), extraction, relationships, tracker, store, executor);
    }

    private ProcessingState state() {
        return tracker.find(document.id()).orElseThrow();
    }

    @Test
    void submitQueuesTheDocumentAndReturnsBeforeTheWorkIsDone() {
        ConceptProcessingService service = service((p, s) -> ONE_CONCEPT, waitingJobs::add);

        service.submit(document);

        assertEquals(ProcessingStatus.QUEUED, state().status());
        assertEquals(1, waitingJobs.size());
        assertTrue(store.find(document.id()).isEmpty());

        waitingJobs.get(0).run(); // now the background job runs
        assertEquals(ProcessingStatus.DONE, state().status());
    }

    @Test
    void successfulRunStoresConceptsAndRelationshipsAndEndsDone() {
        ConceptProcessingService service = service((p, s) -> answer(p), Runnable::run);

        service.submit(document);

        // 1 chunk, counted twice: once for concepts, once for relationships
        assertEquals(new ProcessingState(ProcessingStatus.DONE, 2, 2, null), state());
        KnowledgeGraph graph = store.find(document.id()).orElseThrow();
        assertEquals(List.of("atomicity", "transaction"), graph.concepts().stream().map(c -> c.id()).toList());
        assertEquals(1, graph.relationships().size());
        assertEquals("atomicity--part_of--transaction", graph.relationships().get(0).id());
        assertEquals(RelationshipType.PART_OF, graph.relationships().get(0).type());
    }

    @Test
    void progressContinuesThroughTheRelationshipPass() {
        List<ProcessingState> seen = new ArrayList<>();
        ConceptProcessingService service = service((p, s) -> {
            seen.add(state());
            return answer(p);
        }, Runnable::run);

        service.submit(document);

        assertEquals(List.of(
                new ProcessingState(ProcessingStatus.PROCESSING, 0, 2, null),  // asking for concepts
                new ProcessingState(ProcessingStatus.PROCESSING, 1, 2, null)), // asking for relationships
                seen);
    }

    @Test
    void progressIsVisibleWhileTheModelIsWorking() {
        // the fake AI looks at the tracker while "thinking" about the chunk
        List<ProcessingState> seen = new ArrayList<>();
        ConceptProcessingService service = service((p, s) -> {
            seen.add(state());
            return ONE_CONCEPT;
        }, Runnable::run);

        service.submit(document);

        assertEquals(List.of(new ProcessingState(ProcessingStatus.PROCESSING, 0, 2, null)), seen);
    }

    @Test
    void aiFailureEndsFailedWithTheMessageAndStoresNothing() {
        ConceptProcessingService service = service((p, s) -> {
            throw new AiException("The AI model is not available.", null);
        }, Runnable::run);

        service.submit(document);

        assertEquals(new ProcessingState(ProcessingStatus.FAILED, 0, 2, "The AI model is not available."), state());
        assertTrue(store.find(document.id()).isEmpty());
    }

    @Test
    void unexpectedErrorEndsFailedWithAGeneralMessage() {
        ConceptProcessingService service = service((p, s) -> {
            throw new IllegalStateException("some bug");
        }, Runnable::run);

        service.submit(document);

        assertEquals(ProcessingStatus.FAILED, state().status());
        assertEquals("Processing failed because of an unexpected error.", state().error());
    }

    @Test
    void uploadEventStartsProcessing() {
        ConceptProcessingService service = service((p, s) -> ONE_CONCEPT, Runnable::run);

        service.onDocumentUploaded(new DocumentUploadedEvent(document));

        assertEquals(ProcessingStatus.DONE, state().status());
    }
}
