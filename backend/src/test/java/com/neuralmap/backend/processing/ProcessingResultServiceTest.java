package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.document.DocumentStore;
import com.neuralmap.backend.document.FileStorageService;
import com.neuralmap.backend.document.MetadataStore;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.document.TextExtractionService;
import com.neuralmap.backend.exception.ConceptsNotReadyException;
import com.neuralmap.backend.exception.DocumentNotFoundException;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptCategory;
import com.neuralmap.backend.extraction.KnowledgeGraph;

import tools.jackson.databind.json.JsonMapper;

class ProcessingResultServiceTest {

    private final DocumentStore documentStore = new DocumentStore();
    private final ProcessingTracker tracker = new ProcessingTracker();
    // static: JUnit fills it before the fields below are created, so they can use it
    @TempDir
    static Path tempDir;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final GraphStore graphStore = new GraphStore(tempDir.toString(), jsonMapper);

    // Only DocumentService.get() is used here, so the file services never touch the disk.
    private final DocumentService documents = new DocumentService(
            new FileStorageService("unused"), new TextExtractionService("unused"), documentStore,
            new MetadataStore("unused", jsonMapper), event -> { });

    private final ProcessingResultService service = new ProcessingResultService(documents, tracker, graphStore);

    private final UUID id = UUID.randomUUID();
    private final Concept concept = new Concept("atomicity", "Atomicity", "All or nothing.",
            ConceptCategory.PRINCIPLE, "all operations are rolled back", 2, 2);
    private final KnowledgeGraph graph = new KnowledgeGraph(List.of(concept), List.of());

    private void documentExists() {
        documentStore.save(new Document(id, "notes.pdf", 100, List.of(new PageText(1, "text", false))));
    }

    private String notReadyMessage() {
        return assertThrows(ConceptsNotReadyException.class, () -> service.graph(id)).getMessage();
    }

    @Test
    void unknownDocumentIsNotFound() {
        assertThrows(DocumentNotFoundException.class, () -> service.status(id));
        assertThrows(DocumentNotFoundException.class, () -> service.graph(id));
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
    void graphIsReturnedWhenDone() {
        documentExists();
        tracker.start(id, 1);
        graphStore.save(id, graph);
        tracker.finish(id);

        assertEquals(graph, service.graph(id));
    }

    @Test
    void graphIsNotReadyWhileQueuedOrProcessing() {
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

    @Test
    void savedGraphMakesTheDocumentDoneAfterARestart() {
        documentExists();
        graphStore.save(id, graph);

        // after a restart: empty tracker, fresh store, same folder
        ProcessingResultService afterRestart = new ProcessingResultService(
                documents, new ProcessingTracker(), new GraphStore(tempDir.toString(), jsonMapper));

        assertEquals(new ProcessingState(ProcessingStatus.DONE, 0, 0, null), afterRestart.status(id));
        assertEquals(graph, afterRestart.graph(id));
    }
}
