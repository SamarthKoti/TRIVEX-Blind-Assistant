package org.blindassist.core;

import java.util.*;

/** Plain Java: tracking and speech policy, independent of Android and the model runtime. */
public final class AwarenessEngine {
    public static final String EMPTY_DESCRIPTION =
        "No confident objects detected. This does not mean the path is clear.";
    private static final long TRACK_EXPIRY_MS = 1200, FRESH_MS = 700, REPEAT_MS = 12000;
    private final long globalCooldownMs;
    private final Map<Long, Track> tracks = new LinkedHashMap<>();
    private long nextId = 1, lastUpdate = -1, lastAnnouncement = -1;

    private static final class Track {
        TrackedObject observation;
        int directionFrames = 1;
        long announcedAt = -1;
        Direction announcedDirection;
        Track(TrackedObject observation) { this.observation = observation; }
    }
    private static final class Match {
        final long id; final int index; final float iou;
        Match(long id, int index, float iou) { this.id = id; this.index = index; this.iou = iou; }
    }
    public AwarenessEngine() { this(2500); }
    public AwarenessEngine(long globalCooldownMs) {
        if (globalCooldownMs < 0) throw new IllegalArgumentException("Negative cooldown");
        this.globalCooldownMs = globalCooldownMs;
    }

    public synchronized AwarenessFrame update(List<Detection> detections, long now) {
        if (now < 0) throw new IllegalArgumentException("Use a nonnegative monotonic timestamp.");
        if (lastUpdate > now) reset();
        lastUpdate = now;
        tracks.values().removeIf(t -> now - t.observation.lastSeenMs > TRACK_EXPIRY_MS);
        List<Detection> valid = new ArrayList<>();
        for (Detection d : detections) {
            if (d == null || d.label == null || d.label.trim().isEmpty() || d.label.length() > 100
                || d.box == null || !d.box.isValid() || !Float.isFinite(d.confidence)
                || d.confidence < .5f || d.confidence > 1) continue;
            valid.add(new Detection(d.label.trim(), d.confidence, d.box));
        }
        List<Match> matches = new ArrayList<>();
        for (Track t : tracks.values()) {
            for (int i = 0; i < valid.size(); i++) {
                Detection d = valid.get(i);
                float iou = t.observation.detection.box.iou(d.box);
                if (t.observation.detection.label.equalsIgnoreCase(d.label) && iou >= .2f)
                    matches.add(new Match(t.observation.id, i, iou));
            }
        }
        matches.sort(Comparator.comparingDouble((Match m) -> -m.iou)
            .thenComparingLong(m -> m.id).thenComparingInt(m -> m.index));
        Set<Long> used = new HashSet<>();
        Map<Integer, Long> assignments = new HashMap<>();
        for (Match m : matches) {
            if (!used.contains(m.id) && !assignments.containsKey(m.index)) {
                used.add(m.id); assignments.put(m.index, m.id);
            }
        }
        for (Track t : tracks.values()) {
            if (!used.contains(t.observation.id)) {
                TrackedObject o = t.observation;
                t.observation = new TrackedObject(o.id, o.detection, o.direction, 0, o.lastSeenMs);
                t.directionFrames = 0;
            }
        }
        List<TrackedObject> current = new ArrayList<>();
        for (int i = 0; i < valid.size(); i++) {
            Detection d = valid.get(i);
            Direction direction = direction(d.box);
            Long id = assignments.get(i);
            Track t = id == null ? null : tracks.get(id);
            if (t == null) {
                t = new Track(new TrackedObject(nextId++, d, direction, 1, now));
                tracks.put(t.observation.id, t);
            } else {
                TrackedObject old = t.observation;
                t.directionFrames = old.direction == direction ? t.directionFrames + 1 : 1;
                t.observation = new TrackedObject(old.id, d, direction, old.seenCount + 1, now);
            }
            current.add(t.observation);
        }
        Track candidate = null;
        if (lastAnnouncement < 0 || now - lastAnnouncement >= globalCooldownMs) {
            for (TrackedObject o : current) {
                Track t = tracks.get(o.id);
                if (o.seenCount < 2 || t.directionFrames < 2) continue;
                if (t.announcedAt >= 0 && t.announcedDirection == o.direction && now - t.announcedAt < REPEAT_MS) continue;
                if (candidate == null || compare(o, candidate.observation) < 0) candidate = t;
            }
        }
        Announcement announcement = null;
        if (candidate != null) {
            candidate.announcedAt = now;
            candidate.announcedDirection = candidate.observation.direction;
            lastAnnouncement = now;
            TrackedObject o = candidate.observation;
            announcement = new Announcement(sentence(o), priority(o), o.id);
        }
        return new AwarenessFrame(current, announcement);
    }

    public synchronized String describe(long now) {
        if (lastUpdate < 0 || now < lastUpdate) return EMPTY_DESCRIPTION;
        List<TrackedObject> fresh = new ArrayList<>();
        for (Track t : tracks.values())
            if (t.observation.seenCount >= 2 && now - t.observation.lastSeenMs <= FRESH_MS)
                fresh.add(t.observation);
        fresh.sort(AwarenessEngine::compare);
        Set<String> seen = new HashSet<>();
        StringBuilder summary = new StringBuilder();
        int count = 0;
        for (TrackedObject o : fresh) {
            if (!seen.add(o.detection.label.toLowerCase(Locale.ROOT) + o.direction)) continue;
            if (summary.length() > 0) summary.append(' ');
            summary.append(sentence(o));
            if (++count == 3) break;
        }
        return count == 0 ? EMPTY_DESCRIPTION : summary.toString();
    }
    public synchronized void reset() {
        tracks.clear(); nextId = 1; lastUpdate = -1; lastAnnouncement = -1;
    }
    private static Direction direction(Box b) {
        return b.centerX() < 1f / 3 ? Direction.LEFT : b.centerX() > 2f / 3 ? Direction.RIGHT : Direction.CENTER;
    }
    private static AlertPriority priority(TrackedObject o) {
        return o.direction == Direction.CENTER && o.detection.box.area() >= .16f ? AlertPriority.CAUTION : AlertPriority.INFO;
    }
    private static int compare(TrackedObject a, TrackedObject b) {
        int p = Integer.compare(priority(b).ordinal(), priority(a).ordinal());
        if (p != 0) return p;
        int area = Float.compare(b.detection.box.area(), a.detection.box.area());
        if (area != 0) return area;
        int score = Float.compare(b.detection.confidence, a.detection.confidence);
        return score != 0 ? score : Long.compare(a.id, b.id);
    }
    private static String sentence(TrackedObject o) {
        String label = o.detection.label.toLowerCase(Locale.ROOT);
        label = label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
        String position = o.direction == Direction.CENTER ? "ahead" :
            o.direction == Direction.LEFT ? "on the left" : "on the right";
        return label + " " + position + ".";
    }
}

