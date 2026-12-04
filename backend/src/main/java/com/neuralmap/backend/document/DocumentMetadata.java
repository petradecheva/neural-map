package com.neuralmap.backend.document;

/** Facts about an upload that the PDF file itself doesn't keep; saved as <id>.meta.json. */
public record DocumentMetadata(String fileName, long sizeBytes) {
}
