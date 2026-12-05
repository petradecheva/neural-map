package com.neuralmap.backend.exception;

/** The request itself is wrong (e.g. an empty question). Becomes 400 Bad Request. */
public class InvalidRequestException extends RuntimeException {
    public InvalidRequestException(String message) {
        super(message);
    }
}
