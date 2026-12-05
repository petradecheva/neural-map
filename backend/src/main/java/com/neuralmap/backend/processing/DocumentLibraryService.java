package com.neuralmap.backend.processing;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.neuralmap.backend.document.DocumentService;
import com.neuralmap.backend.exception.DocumentBusyException;

/**
 * The list of documents with their processing status, and deleting a document with everything that belongs to it.
 * It lives in the processing package because it needs both the documents and the processing results.
 */
@Service
public class DocumentLibraryService {

    private final DocumentService documents;
    private final ProcessingResultService results;
    private final ProcessingTracker tracker;
    private final GraphStore graphStore;

    public DocumentLibraryService(DocumentService documents, ProcessingResultService results,
                                  ProcessingTracker tracker, GraphStore graphStore) {
        this.documents = documents;
        this.results = results;
        this.tracker = tracker;
        this.graphStore = graphStore;
    }

    public List<DocumentSummary> list() {
        return documents.list().stream()
                .map(doc -> new DocumentSummary(doc.id(), doc.fileName(), doc.sizeBytes(), doc.pages().size(),
                        results.status(doc.id()).status()))
                .toList();
    }

    /**
     * Deletes the PDF, its metadata and its knowledge graph.
     * Not allowed while the document waits or is being processed: the background job would save its results
     * after the delete and bring part of the document back.
     */
    public void delete(UUID id) {
        ProcessingStatus status = results.status(id).status(); // 404 for unknown ids
        if (status == ProcessingStatus.QUEUED || status == ProcessingStatus.PROCESSING) {
            throw new DocumentBusyException("This document is being processed. Please wait until it is finished.");
        }
        graphStore.delete(id);
        documents.delete(id);
        tracker.remove(id);
    }
}
