package com.neuralmap.backend.processing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class ProcessingTrackerTest {

    private final ProcessingTracker tracker = new ProcessingTracker();
    private final UUID id = UUID.randomUUID();

    @Test
    void unknownDocumentHasNoState() {
        assertTrue(tracker.find(id).isEmpty());
    }

    @Test
    void startSetsProcessingWithZeroDone() {
        tracker.start(id, 5);

        assertEquals(new ProcessingState(ProcessingStatus.PROCESSING, 0, 5, null), tracker.find(id).orElseThrow());
    }

    @Test
    void progressUpdatesTheDoneCount() {
        tracker.start(id, 5);
        tracker.progress(id, 3);

        assertEquals(new ProcessingState(ProcessingStatus.PROCESSING, 3, 5, null), tracker.find(id).orElseThrow());
    }

    @Test
    void finishSetsDoneAndAllChunks() {
        tracker.start(id, 5);
        tracker.progress(id, 2);
        tracker.finish(id);

        assertEquals(new ProcessingState(ProcessingStatus.DONE, 5, 5, null), tracker.find(id).orElseThrow());
    }

    @Test
    void failKeepsTheProgressAndStoresTheMessage() {
        tracker.start(id, 5);
        tracker.progress(id, 2);
        tracker.fail(id, "The AI model is not available.");

        assertEquals(new ProcessingState(ProcessingStatus.FAILED, 2, 5, "The AI model is not available."),
                tracker.find(id).orElseThrow());
    }

    @Test
    void failWorksEvenBeforeStart() {
        // e.g. chunking failed before we knew how many chunks there are
        tracker.fail(id, "Something went wrong.");

        assertEquals(ProcessingStatus.FAILED, tracker.find(id).orElseThrow().status());
    }

    @Test
    void lateProgressDoesNotUndoDoneOrFailed() {
        tracker.start(id, 5);
        tracker.finish(id);
        tracker.progress(id, 1);
        assertEquals(ProcessingStatus.DONE, tracker.find(id).orElseThrow().status());

        UUID other = UUID.randomUUID();
        tracker.start(other, 5);
        tracker.fail(other, "error");
        tracker.progress(other, 4);
        assertEquals(new ProcessingState(ProcessingStatus.FAILED, 0, 5, "error"), tracker.find(other).orElseThrow());
    }

    @Test
    void progressOrFinishForUnknownDocumentIsIgnored() {
        tracker.progress(id, 1);
        tracker.finish(id);

        assertTrue(tracker.find(id).isEmpty());
    }

    @Test
    void documentsAreTrackedSeparately() {
        UUID other = UUID.randomUUID();
        tracker.start(id, 5);
        tracker.start(other, 2);
        tracker.finish(other);

        assertEquals(ProcessingStatus.PROCESSING, tracker.find(id).orElseThrow().status());
        assertEquals(ProcessingStatus.DONE, tracker.find(other).orElseThrow().status());
    }
}
