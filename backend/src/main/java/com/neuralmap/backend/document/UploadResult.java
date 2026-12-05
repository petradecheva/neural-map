package com.neuralmap.backend.document;

/** The uploaded document, and whether it was already there (same file content uploaded before). */
public record UploadResult(Document document, boolean duplicate) {
}
