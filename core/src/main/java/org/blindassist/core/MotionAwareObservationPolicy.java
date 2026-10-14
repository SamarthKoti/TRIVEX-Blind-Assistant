package org.blindassist.core;

/**
 * Selects a confirmed YOLO object observation during phone movement when
 * reliable walking-space evidence is unavailable. This policy never estimates
 * distance, walkability, approach, or a free direction.
 *
 * AwarenessEngine already enforces persistence and announcement cooldowns.
 * We only consume its current confirmed announcement; we do not issue another
 * independent stream of speech events.
 */
public final class MotionAwareObservationPolicy {
    private static final long MAX_OBSERVATION_AGE_MS = 700;
    private static final float MIN_CONFIDENCE = .80f;

    private MotionAwareObservationPolicy() { }

    public static TrackedObject select(
            AwarenessFrame frame,
            SceneState scene,
            long now,
            boolean phoneMoving,
            String navigationMessage) {
        if (!phoneMoving || frame == null || frame.announcement == null
                || scene == null || !scene.fresh(now) || scene.stable) {
            return null;
        }

        // Never replace a specific caution or verified navigation message.
        if (navigationMessage == null || (!navigationMessage.isEmpty()
                && !NavigationGuidance.UNCLEAR.equals(navigationMessage))) {
            return null;
        }

        for (TrackedObject object : frame.objects) {
            if (object == null || object.detection == null
                    || object.detection.box == null || !object.detection.box.isValid()
                    || object.id != frame.announcement.trackId
                    || object.seenCount < 2
                    || !Float.isFinite(object.detection.confidence)
                    || object.detection.confidence < MIN_CONFIDENCE
                    || object.direction == null
                    || object.lastSeenMs < 0 || now < object.lastSeenMs
                    || now - object.lastSeenMs > MAX_OBSERVATION_AGE_MS) {
                continue;
            }
            return object;
        }
        return null;
    }
}
