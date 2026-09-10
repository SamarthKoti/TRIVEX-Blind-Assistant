package org.blindassist.core;
public final class Announcement {
    public final String text;
    public final AlertPriority priority;
    public final long trackId;
    public Announcement(String text, AlertPriority priority, long trackId) {
        this.text = text; this.priority = priority; this.trackId = trackId;
    }
}

