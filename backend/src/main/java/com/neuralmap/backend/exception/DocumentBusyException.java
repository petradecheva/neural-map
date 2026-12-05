package com.neuralmap.backend.exception;

/** The document can't be changed right now, e.g. deleted while it is being processed. Becomes 409 Conflict. */
public class DocumentBusyException extends RuntimeException {
    public DocumentBusyException(String message) {
        super(message);
    }
}
