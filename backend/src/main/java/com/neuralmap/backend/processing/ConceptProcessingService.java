package com.neuralmap.backend.processing;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import com.neuralmap.backend.ai.AiException;
import com.neuralmap.backend.document.Document;
import com.neuralmap.backend.document.DocumentUploadedEvent;
import com.neuralmap.backend.extraction.ChunkingService;
import com.neuralmap.backend.extraction.Concept;
import com.neuralmap.backend.extraction.ConceptExtractionService;
import com.neuralmap.backend.extraction.KnowledgeGraph;
import com.neuralmap.backend.extraction.Relationship;
import com.neuralmap.backend.extraction.RelationshipExtractionService;
import com.neuralmap.backend.extraction.TextChunk;

import jakarta.annotation.PreDestroy;

/**
 * Runs the AI extraction in the background after an upload: first the concepts, then the relationships
 * between them (two passes over the chunks, so the progress counts every chunk twice).
 * Documents are processed one at a time (a single worker thread), because the local model
 * can only work on one request at a time anyway; the others wait with status QUEUED.
 */
@Service
public class ConceptProcessingService {

    private static final Logger log = LoggerFactory.getLogger(ConceptProcessingService.class);

    private final ChunkingService chunking;
    private final ConceptExtractionService extraction;
    private final RelationshipExtractionService relationships;
    private final ProcessingTracker tracker;
    private final GraphStore store;
    private final Executor executor;

    /** Used by Spring: creates its own single background thread. */
    @Autowired
    public ConceptProcessingService(ChunkingService chunking, ConceptExtractionService extraction,
                                    RelationshipExtractionService relationships,
                                    ProcessingTracker tracker, GraphStore store) {
        this(chunking, extraction, relationships, tracker, store, Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "concept-processing");
            thread.setDaemon(true); // don't keep the app alive on shutdown
            return thread;
        }));
    }

    /** Used by tests: they pass an executor that runs the job right away, or later on demand. */
    ConceptProcessingService(ChunkingService chunking, ConceptExtractionService extraction,
                             RelationshipExtractionService relationships,
                             ProcessingTracker tracker, GraphStore store, Executor executor) {
        this.chunking = chunking;
        this.extraction = extraction;
        this.relationships = relationships;
        this.tracker = tracker;
        this.store = store;
        this.executor = executor;
    }

    /** Called by Spring when DocumentService announces a new upload. */
    @EventListener
    public void onDocumentUploaded(DocumentUploadedEvent event) {
        submit(event.document());
    }

    /** Puts a document in the queue; returns immediately. */
    public void submit(Document document) {
        tracker.queue(document.id());
        executor.execute(() -> process(document));
    }

    /** The actual work, running on the background thread. */
    void process(Document document) {
        UUID id = document.id();
        long startTime = System.currentTimeMillis();
        try {
            List<TextChunk> chunks = chunking.chunk(document.pages());
            int passSize = chunks.size();
            tracker.start(id, 2 * passSize); // pass 1: concepts, pass 2: relationships
            log.info("Processing {} ({}): {} chunks", document.fileName(), id, passSize);

            List<Concept> concepts = extraction.extract(chunks, document.pages(),
                    (done, total) -> tracker.progress(id, done));
            List<Relationship> found = relationships.extract(chunks, document.pages(), concepts,
                    (done, total) -> tracker.progress(id, passSize + done));

            store.save(id, new KnowledgeGraph(concepts, found));
            tracker.finish(id);
            log.info("Finished {} in {} s: {} concepts, {} relationships", id,
                    (System.currentTimeMillis() - startTime) / 1000, concepts.size(), found.size());
        } catch (AiException e) {
            // Ollama not running, timeout, ... : the message is meant for the user
            log.warn("Processing {} failed: {}", id, e.getMessage());
            tracker.fail(id, e.getMessage());
        } catch (RuntimeException e) {
            // A bug or something unexpected: log the details, show the user a general message
            log.error("Processing {} failed unexpectedly", id, e);
            tracker.fail(id, "Processing failed because of an unexpected error.");
        }
    }

    /** Stops the background thread when the app shuts down. */
    @PreDestroy
    void shutdown() {
        if (executor instanceof ExecutorService service) {
            service.shutdownNow();
        }
    }
}
