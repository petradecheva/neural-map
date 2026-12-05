package com.neuralmap.backend.processing;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Remembers the processing state of every document (in memory for now).
 * The background job writes to it, HTTP requests read from it, possibly at the same time,
 * so it uses a ConcurrentHashMap and replaces whole (immutable) states.
 */
@Component
public class ProcessingTracker {

    private final Map<UUID, ProcessingState> states = new ConcurrentHashMap<>();

    /** The document waits for its turn. */
    public void queue(UUID id) {
        states.put(id, new ProcessingState(ProcessingStatus.QUEUED, 0, 0, null));
    }

    /** Processing of a document begins. */
    public void start(UUID id, int chunksTotal) {
        states.put(id, new ProcessingState(ProcessingStatus.PROCESSING, 0, chunksTotal, null));
    }

    /** Another chunk is finished. Ignored if the document is not (or no longer) processing. */
    public void progress(UUID id, int chunksDone) {
        states.computeIfPresent(id, (key, state) -> state.status() != ProcessingStatus.PROCESSING ? state
                : new ProcessingState(ProcessingStatus.PROCESSING, chunksDone, state.chunksTotal(), null));
    }

    /** Processing finished successfully. */
    public void finish(UUID id) {
        states.computeIfPresent(id, (key, state) ->
                new ProcessingState(ProcessingStatus.DONE, state.chunksTotal(), state.chunksTotal(), null));
    }

    /** Processing stopped with an error. Keeps the progress so far, so the user sees where it stopped. */
    public void fail(UUID id, String message) {
        states.compute(id, (key, state) -> state == null
                ? new ProcessingState(ProcessingStatus.FAILED, 0, 0, message)
                : new ProcessingState(ProcessingStatus.FAILED, state.chunksDone(), state.chunksTotal(), message));
    }

    /** The current state, or empty if this document was never processed. */
    /** Forgets a document (after it was deleted). */
    public void remove(UUID id) {
        states.remove(id);
    }

    public Optional<ProcessingState> find(UUID id) {
        return Optional.ofNullable(states.get(id));
    }
}
