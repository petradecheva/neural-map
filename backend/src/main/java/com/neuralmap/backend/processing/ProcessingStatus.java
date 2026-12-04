package com.neuralmap.backend.processing;

/** Where the AI processing of a document stands. */
public enum ProcessingStatus {
    /** No processing was started (e.g. the document was reloaded after a restart). Never stored, only reported. */
    NOT_STARTED,
    /** Waiting for its turn: only one document is processed at a time. */
    QUEUED,
    /** The AI is working through the chunks. */
    PROCESSING,
    /** Finished; the results are ready. */
    DONE,
    /** Stopped because of an error (e.g. Ollama not running). */
    FAILED
}
