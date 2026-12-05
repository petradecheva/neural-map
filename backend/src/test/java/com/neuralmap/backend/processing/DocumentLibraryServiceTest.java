package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.neuralmap.backend.ai.AiClient;
import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentMetadata;
import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.document.DocumentStore;
import com.neuralmap.backend.document.FileStorageService;
import com.neuralmap.backend.document.MetadataStore;
import com.neuralmap.backend.document.PageText;
import com.neuralmap.backend.document.TextExtractionService;
import com.neuralmap.backend.exception.DocumentBusyException;
import com.neuralmap.backend.exception.DocumentNotFoundException;
import com.neuralmap.backend.extraction.ChunkingService;
import com.neuralmap.backend.extraction.ConceptExtractionService;
import com.neuralmap.backend.extraction.ConceptPrompt;
import com.neuralmap.backend.extraction.ConceptValidator;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.RelationshipExtractionService;
import com.neuralmap.backend.extraction.RelationshipPrompt;
import com.neuralmap.backend.extraction.RelationshipValidator;

import tools.jackson.databind.json.JsonMapper;

class DocumentLibraryServiceTest {

    @TempDir
    Path tempDir;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final DocumentStore documentStore = new DocumentStore();
    private final ProcessingTracker tracker = new ProcessingTracker();

    private GraphStore graphStore;
    private MetadataStore metadataStore;
    private DocumentLibraryService library;

    // processing jobs are only collected; a test runs them when it wants
    private final List<Runnable> waitingJobs = new java.util.ArrayList<>();
    private final AiClient fakeAi = (prompt, schema) -> prompt.startsWith("You find the relationships")
            ? "{\"relationships\": []}"
            : """
              {"concepts": [{"name": "Fresh Concept", "definition": "New.", "category": "other", "evidence": "x"}]}
              """;

    private final UUID done = UUID.randomUUID();
    private final UUID busy = UUID.randomUUID();

    // set up in each test, because @TempDir is filled only after the fields are created
    private void setUp() throws Exception {
        String dir = tempDir.toString();
        graphStore = new GraphStore(dir, jsonMapper);
        metadataStore = new MetadataStore(dir, jsonMapper);
        DocumentService documents = new DocumentService(new FileStorageService(dir), new TextExtractionService(dir),
                documentStore, metadataStore, event -> { });
        ProcessingResultService results = new ProcessingResultService(documents, tracker, graphStore);
        ConceptExtractionService concepts = new ConceptExtractionService(
                fakeAi, new ConceptPrompt(), new ConceptValidator(), jsonMapper);
        RelationshipExtractionService relationships = new RelationshipExtractionService(
                fakeAi, new RelationshipPrompt(), new RelationshipValidator(), jsonMapper);
        ConceptProcessingService processing = new ConceptProcessingService(
                new ChunkingService(), concepts, relationships, tracker, graphStore, waitingJobs::add);
        library = new DocumentLibraryService(documents, results, tracker, graphStore, processing);

        addDocument(done, "b-lecture.pdf");
        graphStore.save(done, new KnowledgeGraph(List.of(), List.of()));
        tracker.start(done, 2);
        tracker.finish(done);

        addDocument(busy, "A-notes.pdf");
        tracker.start(busy, 4);
    }

    private void addDocument(UUID id, String name) throws Exception {
        Files.writeString(tempDir.resolve(id + ".pdf"), "%PDF- fake");
        metadataStore.save(id, new DocumentMetadata(name, 10, null));
        documentStore.save(new Document(id, name, 10, List.of(
                new PageText(1, "Fresh Concept is explained on this page with enough words.", false),
                new PageText(2, "More text on the second page of this document.", false))));
    }

    @Test
    void listShowsAllDocumentsSortedByNameWithTheirStatus() throws Exception {
        setUp();

        assertEquals(List.of(
                new DocumentSummary(busy, "A-notes.pdf", 10, 2, ProcessingStatus.PROCESSING),
                new DocumentSummary(done, "b-lecture.pdf", 10, 2, ProcessingStatus.DONE)), library.list());
    }

    @Test
    void deleteRemovesTheFilesTheGraphAndTheDocument() throws Exception {
        setUp();

        library.delete(done);

        assertFalse(Files.exists(tempDir.resolve(done + ".pdf")));
        assertFalse(Files.exists(tempDir.resolve(done + ".meta.json")));
        assertFalse(Files.exists(tempDir.resolve(done + ".concepts.json")));
        assertTrue(graphStore.find(done).isEmpty());
        assertTrue(tracker.find(done).isEmpty());
        assertEquals(List.of(busy), library.list().stream().map(DocumentSummary::id).toList());
    }

    @Test
    void deletedDocumentIsNotFoundAnymore() throws Exception {
        setUp();
        library.delete(done);

        assertThrows(DocumentNotFoundException.class, () -> library.delete(done));
    }

    @Test
    void documentBeingProcessedCannotBeDeleted() throws Exception {
        setUp();

        assertThrows(DocumentBusyException.class, () -> library.delete(busy));
        tracker.queue(busy);
        assertThrows(DocumentBusyException.class, () -> library.delete(busy));
        assertTrue(Files.exists(tempDir.resolve(busy + ".pdf")));
    }

    @Test
    void failedDocumentCanBeDeleted() throws Exception {
        setUp();
        tracker.fail(busy, "The AI model is not available.");

        library.delete(busy);

        assertFalse(Files.exists(tempDir.resolve(busy + ".pdf")));
    }

    @Test
    void unknownDocumentIsNotFound() throws Exception {
        setUp();

        assertThrows(DocumentNotFoundException.class, () -> library.delete(UUID.randomUUID()));
    }

    // ---- process again

    @Test
    void doneDocumentCanBeProcessedAgainAndGetsANewGraph() throws Exception {
        setUp();

        ProcessingState state = library.reprocess(done);

        assertEquals(ProcessingStatus.QUEUED, state.status());
        assertEquals(1, waitingJobs.size());
        waitingJobs.get(0).run(); // the background job
        assertEquals(ProcessingStatus.DONE, tracker.find(done).orElseThrow().status());
        assertEquals("fresh-concept", graphStore.find(done).orElseThrow().concepts().get(0).id());
    }

    @Test
    void documentBeingProcessedCannotBeProcessedAgain() throws Exception {
        setUp();

        assertThrows(DocumentBusyException.class, () -> library.reprocess(busy));
        assertTrue(waitingJobs.isEmpty());
    }

    @Test
    void unknownDocumentCannotBeProcessed() throws Exception {
        setUp();

        assertThrows(DocumentNotFoundException.class, () -> library.reprocess(UUID.randomUUID()));
    }
}
