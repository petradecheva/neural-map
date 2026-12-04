package com.neuralmap.backend.extraction;

/**
 * Gets told after every chunk how far the extraction is.
 * A functional interface (one method), so a lambda can be passed: (done, total) -> ...
 */
@FunctionalInterface
public interface ProgressListener {

    void chunkDone(int done, int total);

    /** A listener that does nothing, for callers that don't need progress. */
    ProgressListener NONE = (done, total) -> { };
}
