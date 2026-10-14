package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

/** Speech ordering tests; all timestamps are monotonic milliseconds. */
public class SceneContextQueueTest {
    @Test public void temporarySpeakerBusyDoesNotLoseGeminiObservation() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A chair stands near a table.", 10000, 11000, "", 0));
        assertNull(queue.ready(11200, false, 0, "", 0));
        assertEquals("A chair stands near a table.",
                queue.ready(11500, true, 0, "", 0));
        assertEquals(1500L, queue.ageMs(11500));
        queue.consumed();
        assertEquals(-1L, queue.ageMs(11600));
        assertNull(queue.ready(11600, true, 0, "", 0));
    }

    @Test public void localWarningAlwaysHasTimeToFinishFirst() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("The chair is beside a doorway.", 10000, 11000, "", 0));
        assertNull(queue.ready(12000, true, 11000, "", 0));
        assertNull(queue.ready(13499, true, 11000, "", 0));
        assertNotNull(queue.ready(13500, true, 11000, "", 0));
    }

    @Test public void expiredCameraObservationsNeverSpeak() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A person is standing by a chair.", 10000, 11000, "", 0));
        assertNull(queue.ready(19001, true, 0, "", 0));
        assertNull(queue.ready(19002, true, 0, "", 0));
        assertFalse(queue.offer("A stale observation.", 10000, 20000, "", 0));
    }

    @Test public void newerContextReplacesOlderPendingContext() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A chair is on the left.", 10000, 11000, "", 0));
        assertTrue(queue.offer("A chair is next to a desk.", 11200, 11500, "", 0));
        assertEquals("A chair is next to a desk.",
                queue.ready(12000, true, 0, "", 0));
    }

    @Test public void rejectsUnsafeCommandsSkipsAndRepeatedDescriptions() {
        SceneContextQueue queue = new SceneContextQueue();
        assertFalse(queue.offer("SKIP", 10000, 11000, "", 0));
        assertFalse(queue.offer("Move left. The path is clear.", 10000, 11000, "", 0));
        assertFalse(queue.offer("A chair ahead.", 10000, 11000, "A chair ahead.", 0));
        assertNull(queue.ready(12000, true, 0, "", 0));
    }

    @Test public void spacingAndReplayChecksHappenAgainBeforePlayback() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A chair is facing a window.", 10000, 11000, "Old view.", 5000));
        assertNull(queue.ready(11500, true, 0, "Old view.", 10000));
        assertEquals("A chair is facing a window.",
                queue.ready(15000, true, 0, "Old view.", 10000));
        assertNull(queue.ready(15100, true, 0, "A chair is facing a window.", 10000));
    }

    @Test public void clearingQueueOnCameraStopPreventsOldSessionSpeech() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A door is ahead.", 10000, 10500, "", 0));
        queue.clear();
        assertNull(queue.ready(11000, true, 0, "", 0));
    }

    @Test public void contextNotLostJustBecauseOfLocalWarningCooldown() {
        SceneContextQueue queue = new SceneContextQueue();
        assertTrue(queue.offer("A table stands by the door.", 10000, 10500, "", 0));
        assertNull(queue.ready(12000, true, 11000, "", 0));
        assertNotNull(queue.ready(13500, true, 11000, "", 0));
    }
}
