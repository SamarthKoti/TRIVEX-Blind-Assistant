package org.blindassist.core;
public final class TrackedObject {
    public final long id, lastSeenMs;
    public final Detection detection;
    public final Direction direction;
    public final int seenCount;
    public TrackedObject(long id, Detection detection, Direction direction, int seenCount, long lastSeenMs) {
        this.id = id; this.detection = detection; this.direction = direction;
        this.seenCount = seenCount; this.lastSeenMs = lastSeenMs;
    }
}

