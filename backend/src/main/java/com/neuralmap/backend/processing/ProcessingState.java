package com.neuralmap.backend.processing;

/**
 * A snapshot of the processing of one document. Records can't be changed,
 * so every update creates a new state; that keeps it safe to read from another thread.
 *
 * @param chunksDone  how many chunks are finished (also counts chunks that were skipped)
 * @param chunksTotal how many chunks the document has
 * @param error       a message for the user when the status is FAILED, otherwise null
 */
public record ProcessingState(ProcessingStatus status, int chunksDone, int chunksTotal, String error) {
}
