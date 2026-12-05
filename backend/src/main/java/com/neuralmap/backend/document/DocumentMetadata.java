package com.neuralmap.backend.document;

/**
 * Facts about an upload that the PDF file itself doesn't keep; saved as <id>.meta.json.
 *
 * @param contentHash SHA-256 fingerprint of the PDF bytes, used to recognise the same file uploaded again.
 *                    Null in files saved before it existed (it is then computed at startup).
 */
public record DocumentMetadata(String fileName, long sizeBytes, String contentHash) {
}
