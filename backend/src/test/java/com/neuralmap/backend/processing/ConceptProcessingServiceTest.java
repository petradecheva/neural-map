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

import tools.jackson.databind.json.JsonMapper;

class ConceptProcessingServiceTest {

    private static final String ONE_CONCEPT = """
            {"concepts": [{"name": "Atomicity", "definition": "All or nothing.", "category": "principle",
                           "evidence": "all operations are rolled back"}]}
            """;

    private final ProcessingTracker tracker = new ProcessingTracker();
    @TempDir
    static Path tempDir;

    private final ConceptStore store = new ConceptStore(tempDir.toString(), JsonMapper.builder().build());

    private final Document document = new Document(UUID.randomUUID(), "notes.pdf", 100, List.of(
            new PageText(1, "Atomicity: if an error occurs during the execution of the transaction, all operations are rolled back.", false)));

    // Jobs given to this "executor" are only collected; the test decides when to run them.
    private final List<Runnable> waitingJobs = new ArrayList<>();

    private ConceptProcessingService service(AiClient ai, Executor executor) {
        ConceptExtractionService extraction = new ConceptExtractionService(
                ai, new ConceptPrompt(), new ConceptValidator(), JsonMapper.builder().build());
        return new ConceptProcessingService(new ChunkingService(), extraction, tracker, store, executor);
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
    void successfulRunStoresConceptsAndEndsDone() {
        ConceptProcessingService service = service((p, s) -> ONE_CONCEPT, Runnable::run);

        service.submit(document);

        assertEquals(new ProcessingState(ProcessingStatus.DONE, 1, 1, null), state());
        assertEquals("atomicity", store.find(document.id()).orElseThrow().get(0).id());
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

        assertEquals(List.of(new ProcessingState(ProcessingStatus.PROCESSING, 0, 1, null)), seen);
    }

    @Test
    void aiFailureEndsFailedWithTheMessageAndStoresNothing() {
        ConceptProcessingService service = service((p, s) -> {
            throw new AiException("The AI model is not available.", null);
        }, Runnable::run);

        service.submit(document);

        assertEquals(new ProcessingState(ProcessingStatus.FAILED, 0, 1, "The AI model is not available."), state());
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
