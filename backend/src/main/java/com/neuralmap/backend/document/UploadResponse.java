package com.neuralmap.backend.document;

import java.util.UUID;

/**
 * What the backend sends back after an upload.
 *
 * @param duplicate true if the same file was uploaded before: this is the existing document, nothing new was saved
 */
public record UploadResponse(UUID id, String fileName, long sizeBytes, int pageCount, boolean duplicate) {
}
