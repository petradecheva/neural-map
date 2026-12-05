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
import com.neuralmap.backend.extraction.KnowledgeGraph;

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
        library = new DocumentLibraryService(documents, results, tracker, graphStore);

        addDocument(done, "b-lecture.pdf");
        graphStore.save(done, new KnowledgeGraph(List.of(), List.of()));
        tracker.start(done, 2);
        tracker.finish(done);

        addDocument(busy, "A-notes.pdf");
        tracker.start(busy, 4);
    }

    private void addDocument(UUID id, String name) throws Exception {
        Files.writeString(tempDir.resolve(id + ".pdf"), "%PDF- fake");
        metadataStore.save(id, new DocumentMetadata(name, 10));
        documentStore.save(new Document(id, name, 10, List.of(new PageText(1, "text", false), new PageText(2, "more", false))));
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
}
