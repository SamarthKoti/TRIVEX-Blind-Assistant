package org.blindassist.core;

/**
 * A single, bounded pending Gemini camera observation. The caller gives urgent
 * local warnings priority and invokes {@link #ready} only on the UI thread.
 *
 * Nothing in this class asserts that walking space is open or estimates depth.
 * It does not retain images or a history of scene descriptions.
 */
public final class SceneContextQueue {
    private static final long MAX_AGE_MS = 9000;
    private static final long AFTER_LOCAL_WARNING_MS = 2500;
    private static final long BETWEEN_CONTEXT_MS = 5000;

    private String pending;
    private long capturedAt = -1;

    /** Admit only a fresh, observation-only description; replace an older pending one. */
    public boolean offer(String text, long capturedAt, long now,
                         String lastSpoken, long lastSpokenAt) {
        if (!CameraContextSpeech.eligible(text, capturedAt, now,
                lastSpoken == null ? "" : lastSpoken, lastSpokenAt)
                || now - capturedAt > MAX_AGE_MS) {
            return false;
        }
        pending = text.trim();
        this.capturedAt = capturedAt;
        return true;
    }

    /**
     * Peek without consuming. A busy speaker or recent local warning defers
     * context; obsolete or duplicated context is discarded instead of spoken.
     */
    public String ready(long now, boolean speakerIdle, long lastLocalWarningAt,
                        String lastSpoken, long lastSpokenAt) {
        if (pending == null) return null;
        if (now < capturedAt || now - capturedAt > MAX_AGE_MS
                || pending.equalsIgnoreCase(lastSpoken == null ? "" : lastSpoken.trim())) {
            clear();
            return null;
        }
        if (!speakerIdle || (lastLocalWarningAt > 0
                && (now < lastLocalWarningAt || now - lastLocalWarningAt < AFTER_LOCAL_WARNING_MS))
                || (lastSpokenAt > 0
                && (now < lastSpokenAt || now - lastSpokenAt < BETWEEN_CONTEXT_MS))) {
            return null;
        }
        if (!CameraContextSpeech.eligible(pending, capturedAt, now,
                lastSpoken == null ? "" : lastSpoken, lastSpokenAt)) {
            clear();
            return null;
        }
        return pending;
    }

    /** Age of the pending image observation for labeling delayed speech. */
    public long ageMs(long now) {
        return pending == null || now < capturedAt ? -1 : now - capturedAt;
    }

    /** Call after TTS has accepted the description. */
    public void consumed() { clear(); }

    /** Call on camera stop, mute, or session change. */
    public void clear() { pending = null; capturedAt = -1; }
}
