package org.blindassist.core;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
public final class AwarenessFrame {
    public final List<TrackedObject> objects;
    /** Null when there is nothing new to announce. */
    public final Announcement announcement;
    public AwarenessFrame(List<TrackedObject> objects, Announcement announcement) {
        this.objects = Collections.unmodifiableList(new ArrayList<>(objects));
        this.announcement = announcement;
    }
}

