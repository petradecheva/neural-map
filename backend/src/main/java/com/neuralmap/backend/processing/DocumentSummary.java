package com.neuralmap.backend.processing;

import java.util.UUID;

/** One row in the document list: the file and how far its processing is. */
public record DocumentSummary(UUID id, String fileName, long sizeBytes, int pageCount, ProcessingStatus status) {
}
