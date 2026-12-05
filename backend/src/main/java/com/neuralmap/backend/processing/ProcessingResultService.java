package com.neuralmap.backend.processing;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.exception.ConceptsNotReadyException;
import com.neuralmap.backend.extraction.KnowledgeGraph;

/** Answers "how far is the processing?" and "give me the results" for the API. */
@Service
public class ProcessingResultService {

    private final DocumentService documents;
    private final ProcessingTracker tracker;
    private final GraphStore store;

    public ProcessingResultService(DocumentService documents, ProcessingTracker tracker, GraphStore store) {
        this.documents = documents;
        this.tracker = tracker;
        this.store = store;
    }

    /**
     * The processing state. If the tracker knows nothing (e.g. after a restart) but a graph is saved on disk,
     * it is DONE (chunk counts are unknown then, so 0). NOT_STARTED if there is nothing at all.
     */
    public ProcessingState status(UUID id) {
        documents.get(id); // throws DocumentNotFoundException (404) for unknown ids
        return tracker.find(id)
                .or(() -> store.find(id).map(saved -> new ProcessingState(ProcessingStatus.DONE, 0, 0, null)))
                .orElse(new ProcessingState(ProcessingStatus.NOT_STARTED, 0, 0, null));
    }

    /** The knowledge graph, but only when processing is DONE; otherwise ConceptsNotReadyException (409). */
    public KnowledgeGraph graph(UUID id) {
        ProcessingState state = status(id);
        return switch (state.status()) {
            case DONE -> store.find(id).orElseThrow(
                    () -> new ConceptsNotReadyException("The concepts of this document are missing. Please upload it again."));
            case QUEUED -> throw new ConceptsNotReadyException("The document is waiting to be processed.");
            case PROCESSING -> throw new ConceptsNotReadyException(
                    "The document is still being processed (%d of %d parts done).".formatted(state.chunksDone(), state.chunksTotal()));
            case FAILED -> throw new ConceptsNotReadyException("Processing failed: " + state.error());
            case NOT_STARTED -> throw new ConceptsNotReadyException("This document has not been processed.");
        };
    }
}
