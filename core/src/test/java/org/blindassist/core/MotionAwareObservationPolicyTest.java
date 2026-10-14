package org.blindassist.core;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

/** The motion fallback is object narration, never walking clearance. */
public class MotionAwareObservationPolicyTest {
    private static Detection chair(float confidence) {
        return new Detection("chair", confidence, new Box(.40f, .20f, .65f, .90f));
    }

    private static AwarenessFrame announced(float confidence, long now) {
        AwarenessEngine awareness = new AwarenessEngine();
        awareness.update(Collections.singletonList(chair(confidence)), now - 100);
        return awareness.update(Collections.singletonList(chair(confidence)), now);
    }

    private static SceneState scene(AwarenessFrame frame, long at, boolean stable) {
        FrameQuality quality = new FrameQuality(120, 40, 15, stable ? 1 : 40, true);
        return new ScenePerceptionEngine().update(frame.objects, quality, at, at);
    }

    @Test public void confirmedObjectCanBeObservedDuringPhoneMovement() {
        AwarenessFrame frame = announced(.95f, 300);
        assertNotNull(frame.announcement);
        SceneState unstable = scene(frame, 300, false);
        assertFalse(unstable.stable);
        TrackedObject selected = MotionAwareObservationPolicy.select(
                frame, unstable, 300, true, NavigationGuidance.UNCLEAR);
        assertNotNull(selected);
        assertEquals("chair", selected.detection.label);
        assertEquals(Direction.CENTER, selected.direction);
        assertEquals("chair · ahead.", LanguageText.object("en", selected.detection.label, selected.direction));
    }

    @Test public void noExtraSpeechForStationaryOrStableScenes() {
        AwarenessFrame frame = announced(.95f, 300);
        SceneState unstable = scene(frame, 300, false);
        SceneState stable = scene(frame, 300, true);
        assertNull(MotionAwareObservationPolicy.select(frame, unstable, 300, false, NavigationGuidance.UNCLEAR));
        assertNull(MotionAwareObservationPolicy.select(frame, stable, 300, true, NavigationGuidance.UNCLEAR));
    }

    @Test public void neverReplacesAnExplicitObstacleWarning() {
        AwarenessFrame frame = announced(.95f, 300);
        SceneState unstable = scene(frame, 300, false);
        assertNull(MotionAwareObservationPolicy.select(
                frame, unstable, 300, true, "Obstacle ahead. Stop and rescan."));
        // A cooldown-suppressed generic warning may allow the confirmed object notice.
        assertNotNull(MotionAwareObservationPolicy.select(frame, unstable, 300, true, ""));
    }

    @Test public void rejectsLowConfidenceAndStaleObservations() {
        AwarenessFrame lowConfidence = announced(.75f, 300);
        assertNotNull(lowConfidence.announcement);
        assertNull(MotionAwareObservationPolicy.select(lowConfidence,
                scene(lowConfidence, 300, false), 300, true, NavigationGuidance.UNCLEAR));

        AwarenessFrame confirmed = announced(.95f, 300);
        assertNull(MotionAwareObservationPolicy.select(confirmed,
                scene(confirmed, 300, false), 1001, true, NavigationGuidance.UNCLEAR));
    }

    @Test public void firstUnconfirmedFrameAndNoObjectsNeverTrigger() {
        AwarenessEngine awareness = new AwarenessEngine();
        AwarenessFrame first = awareness.update(Collections.singletonList(chair(.95f)), 300);
        assertNull(first.announcement);
        assertNull(MotionAwareObservationPolicy.select(first,
                scene(first, 300, false), 300, true, NavigationGuidance.UNCLEAR));
        AwarenessFrame empty = awareness.update(Collections.emptyList(), 400);
        assertNull(MotionAwareObservationPolicy.select(empty,
                scene(empty, 400, false), 400, true, NavigationGuidance.UNCLEAR));
    }
}
