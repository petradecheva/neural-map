package com.neuralmap.backend.document;

/**
 * Announced (published) after a document was uploaded and its text extracted.
 * Other parts of the app can listen for it with @EventListener, without DocumentService knowing about them.
 */
public record DocumentUploadedEvent(Document document) {
}
