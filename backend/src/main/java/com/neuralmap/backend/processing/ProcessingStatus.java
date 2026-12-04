package com.neuralmap.backend.processing;

/** Where the AI processing of a document stands. */
public enum ProcessingStatus {
    /** The AI is working through the chunks. */
    PROCESSING,
    /** Finished; the results are ready. */
    DONE,
    /** Stopped because of an error (e.g. Ollama not running). */
    FAILED
}
