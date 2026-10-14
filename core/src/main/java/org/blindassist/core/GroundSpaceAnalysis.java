package org.blindassist.core;

import java.util.*;

/** Lower-image occupancy evidence, NOT a ground plane or proof of walking clearance.
 * No bundled model supplies ground/clearance evidence, so positive traversal is never emitted.
 * O(3 * tracks) work; no pixels, model inference, network access, or speech. */
public final class GroundSpaceAnalysis {
    public enum State { UNKNOWN, BLOCKED, POTENTIALLY_TRAVERSABLE }
    public enum Evidence { NO_GROUND_OR_CLEARANCE, UNSTABLE_FRAME, STALE_FRAME,
        INSUFFICIENT_OBSTACLE_EVIDENCE, TRACKED_OBJECT_OVERLAP }
    public static final class Region {
        public final State state;
        public final Evidence evidence;
        /** Detector confidence only; never confidence in walking safety. */
        public final double confidence;
        public final int agreement;
        public final long timestamp;
        private Region(State state,Evidence evidence,double confidence,int agreement,long timestamp) {
            this.state=state;this.evidence=evidence;this.confidence=confidence;
            this.agreement=agreement;this.timestamp=timestamp;
        }
        public boolean fresh(long now) {return timestamp>=0 && now>=timestamp && now-timestamp<=700;}
        /** BLOCKED means persistent object occupancy in the image, not a measured physical barrier. */
        public State stateAt(long now) {return fresh(now)?state:State.UNKNOWN;}
    }
    private static final class Support {
        final String label;
        final int count;
        final double confidence;
        final long lastSeen;
        Support(String label,int count,double confidence,long lastSeen) {
            this.label=label;this.count=count;this.confidence=confidence;this.lastSeen=lastSeen;
        }
    }
    private final Map<Direction,Map<Long,Support>> previous=new EnumMap<>(Direction.class);
    private long lastFrame=-1;

    public Map<Direction,Region> update(List<TrackedObject> tracks,boolean stable,long capturedAt,long now) {
        boolean fresh=capturedAt>=0 && capturedAt>lastFrame && now>=capturedAt && now-capturedAt<=700;
        boolean continuous=lastFrame>=0 && capturedAt>lastFrame && capturedAt-lastFrame<=700;
        lastFrame=Math.max(lastFrame,capturedAt);
        if(!fresh || !stable) {
            previous.clear();
            return unknown(capturedAt,fresh?Evidence.UNSTABLE_FRAME:Evidence.STALE_FRAME);
        }
        if(!continuous)previous.clear();
        EnumMap<Direction,Region> result=new EnumMap<>(Direction.class);
        for(Direction direction:Direction.values()) {
            Map<Long,Support> current=new HashMap<>();
            Map<Long,Support> prior=previous.getOrDefault(direction,Collections.emptyMap());
            Support best=null;
            for(TrackedObject t:tracks) {
                if(t==null || t.detection==null || t.detection.box==null || !t.detection.box.isValid()
                        || t.detection.label==null || t.detection.label.trim().isEmpty()
                        || !Float.isFinite(t.detection.confidence) || t.detection.confidence<.9f
                        || t.detection.confidence>1 || t.seenCount<3 || t.lastSeenMs<0
                        || now<t.lastSeenMs || now-t.lastSeenMs>700 || t.lastSeenMs<capturedAt
                        || !overlaps(t.detection.box,direction))continue;
                Support old=prior.get(t.id);
                String label=t.detection.label.toLowerCase(Locale.ROOT);
                boolean continued=old!=null && old.label.equals(label) && t.lastSeenMs>old.lastSeen;
                int count=continued?Math.min(3,old.count+1):1;
                double confidence=continued?Math.min(old.confidence,t.detection.confidence):t.detection.confidence;
                Support support=new Support(label,count,confidence,t.lastSeenMs);
                // Replayed observations cannot build agreement across fresh frames.
                if(old!=null && t.lastSeenMs<=old.lastSeen)continue;
                current.put(t.id,support);
                if(best==null || support.count>best.count || support.count==best.count && support.confidence>best.confidence)best=support;
            }
            previous.put(direction,current);
            boolean blocked=best!=null && best.count>=3;
            result.put(direction,new Region(blocked?State.BLOCKED:State.UNKNOWN,
                blocked?Evidence.TRACKED_OBJECT_OVERLAP:best==null?Evidence.NO_GROUND_OR_CLEARANCE:Evidence.INSUFFICIENT_OBSTACLE_EVIDENCE,
                best==null?0:best.confidence,best==null?0:best.count,capturedAt));
        }
        return Collections.unmodifiableMap(result);
    }
    private static boolean overlaps(Box b,Direction direction) {
        float left=direction==Direction.LEFT?0:direction==Direction.CENTER?1f/3:2f/3;
        float right=direction==Direction.LEFT?1f/3:direction==Direction.CENTER?2f/3:1;
        float area=Math.max(0,Math.min(right,b.right)-Math.max(left,b.left))
            *Math.max(0,b.bottom-Math.max(.55f,b.top));
        // At least 10% of the lower image tile; a heuristic for occupancy only.
        return area/((right-left)*.45f)>=.10f;
    }
    static Map<Direction,Region> unknown(long timestamp) {return unknown(timestamp,Evidence.NO_GROUND_OR_CLEARANCE);}
    private static Map<Direction,Region> unknown(long timestamp,Evidence reason) {
        EnumMap<Direction,Region> result=new EnumMap<>(Direction.class);
        for(Direction d:Direction.values())result.put(d,new Region(State.UNKNOWN,reason,0,0,timestamp));
        return Collections.unmodifiableMap(result);
    }
    public void reset(){previous.clear();lastFrame=-1;}
}
