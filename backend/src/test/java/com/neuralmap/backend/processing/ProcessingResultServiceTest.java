package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.document.DocumentStore;
import com.neuralmap.backend.document.FileStorageService;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.document.TextExtractionService;
import com.neuralmap.backend.exception.ConceptsNotReadyException;
import com.neuralmap.backend.exception.DocumentNotFoundException;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;

class ProcessingResultServiceTest {

    private final DocumentStore documentStore = new DocumentStore();
    private final ProcessingTracker tracker = new ProcessingTracker();
    private final ConceptStore conceptStore = new ConceptStore();

    // Only DocumentService.get() is used here, so the file services never touch the disk.
    private final DocumentService documents = new DocumentService(
            new FileStorageService("unused"), new TextExtractionService("unused"), documentStore, event -> { });

    private final ProcessingResultService service = new ProcessingResultService(documents, tracker, conceptStore);

    private final UUID id = UUID.randomUUID();
    private final Concept concept = new Concept("atomicity", "Atomicity", "All or nothing.",
            ConceptCategory.PRINCIPLE, "all operations are rolled back", 2, 2);

    private void documentExists() {
        documentStore.save(new Document(id, "notes.pdf", 100, List.of(new PageText(1, "text", false))));
    }

    private String notReadyMessage() {
        return assertThrows(ConceptsNotReadyException.class, () -> service.concepts(id)).getMessage();
    }

    @Test
    void unknownDocumentIsNotFound() {
        assertThrows(DocumentNotFoundException.class, () -> service.status(id));
        assertThrows(DocumentNotFoundException.class, () -> service.concepts(id));
    }

    @Test
    void documentWithoutProcessingIsNotStarted() {
        documentExists();

        assertEquals(new ProcessingState(ProcessingStatus.NOT_STARTED, 0, 0, null), service.status(id));
        assertEquals("This document has not been processed.", notReadyMessage());
    }

    @Test
    void statusComesFromTheTracker() {
        documentExists();
        tracker.start(id, 5);
        tracker.progress(id, 2);

        assertEquals(new ProcessingState(ProcessingStatus.PROCESSING, 2, 5, null), service.status(id));
    }

    @Test
    void conceptsAreReturnedWhenDone() {
        documentExists();
        tracker.start(id, 1);
        conceptStore.save(id, List.of(concept));
        tracker.finish(id);

        assertEquals(List.of(concept), service.concepts(id));
    }

    @Test
    void conceptsAreNotReadyWhileQueuedOrProcessing() {
        documentExists();
        tracker.queue(id);
        assertEquals("The document is waiting to be processed.", notReadyMessage());

        tracker.start(id, 5);
        tracker.progress(id, 2);
        assertEquals("The document is still being processed (2 of 5 parts done).", notReadyMessage());
    }

    @Test
    void failedProcessingExplainsWhy() {
        documentExists();
        tracker.start(id, 5);
        tracker.fail(id, "The AI model is not available.");

        assertEquals("Processing failed: The AI model is not available.", notReadyMessage());
    }
}
