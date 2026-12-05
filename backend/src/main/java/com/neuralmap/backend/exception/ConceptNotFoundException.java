package com.neuralmap.backend.exception;

/** A concept id that is not in the document's graph. Becomes 404 Not Found. */
public class ConceptNotFoundException extends RuntimeException {
    public ConceptNotFoundException(String message) {
        super(message);
    }
}
