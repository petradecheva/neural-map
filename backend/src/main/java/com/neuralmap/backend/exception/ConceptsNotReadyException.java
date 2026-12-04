package com.neuralmap.backend.exception;

/** The concepts of a document were requested, but processing is not finished (or failed). Becomes 409 Conflict. */
public class ConceptsNotReadyException extends RuntimeException {
    public ConceptsNotReadyException(String message) {
        super(message);
    }
}
