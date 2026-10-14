package org.blindassist.core;

import java.util.HashMap;
import java.util.Map;

/** Non-safety speech deduplication. New confirmed risks may still interrupt narration.
 * This gates repeated announcements, NOT detection or the navigation assessment. */
public final class CameraSpeechQuietPolicy {
    private static final long STATIONARY_REPEAT_MS=90000;
    private static final long NEW_HAZARD_MIN_MS=1000, ID_HANDOFF_MS=1200;
    public static final String SCAN_ADVICE="While standing still, scan left and right with your camera.";
    private Episode currentEpisode,pendingScan;
    private long scanCautionAt=-1;
    private long nextEpisode=1;
    private final Map<String,Episode> episodes=new HashMap<>();
    private static final class Episode {
        long id,trackId,lastSeen;
        String label;
        Direction direction;
        Box box;
        boolean scanAdvised;
    }
    private static final long RECENT_MOTION_MS=2500;
    private static final long MOVING_REPEAT_MIN_MS=3000;
    private long lastWarningAt=-1,lastMotionAt=-1;
    private String lastWarning="",lastObstacleKey="";
    private final Map<String,Long> warningSpeech=new HashMap<>();
    private final Map<String,Long> objectSpeech=new HashMap<>();

    public void observeMotion(boolean moving,long now) {
        if(moving && now>=0)lastMotionAt=now;
    }
    private boolean recentMotion(long now) {
        return lastMotionAt>=0 && now>=lastMotionAt && now-lastMotionAt<=RECENT_MOTION_MS;
    }
    private static boolean obstacle(String warning) {
        return warning!=null && (warning.startsWith("Obstacle ahead.") || warning.endsWith(". Stop and rescan.") && !NavigationGuidance.UNCLEAR.equals(warning));
    }
    public boolean maySpeakWarning(String warning,SceneState scene,long now) {
        if(warning==null || warning.trim().isEmpty() || now<0)return false;
        // Observation bookkeeping is not a delivery acknowledgement.
        String episode=obstacle(warning)?episodeKey(warning,scene,now):"";
        if(lastWarningAt<0 || now<lastWarningAt)return true;
        long elapsed=now-lastWarningAt;
        if(elapsed<NEW_HAZARD_MIN_MS)return false;
        if(obstacle(warning)) {
            String key=episode;
            Long spoken=warningSpeech.get(key);
            if(!key.isEmpty() && (spoken==null || now-spoken>=STATIONARY_REPEAT_MS))return true;
            if(key.isEmpty() && (!obstacle(lastWarning) || !warning.equals(lastWarning)))return true;
        }
        // A turn/movement can invalidate the previous observation.
        if(recentMotion(now) && elapsed>=MOVING_REPEAT_MIN_MS)return true;
        // No 3-15 second repeats simply because confidence oscillated.
        return elapsed>=STATIONARY_REPEAT_MS;
    }
    public void warningSpoken(String warning,SceneState scene,long now) {
        if(warning==null || warning.isEmpty() || now<0)return;
        lastWarning=warning;lastWarningAt=now;
        lastObstacleKey=obstacle(warning) ? episodeKey(warning,scene,now) : "";
        warningSpeech.entrySet().removeIf(e->now-e.getValue()>=STATIONARY_REPEAT_MS);
        if(!lastObstacleKey.isEmpty())warningSpeech.put(lastObstacleKey,now);
        if(currentEpisode!=null && lastObstacleKey.startsWith("episode:")) {
            pendingScan=currentEpisode;scanCautionAt=now;
            SceneState.ObjectState object=NavigationGuidance.selected(scene,now);
            if(object!=null)objectSpoken(NavigationGuidance.observation(object.track),now);
        }
    }
    private String episodeKey(String warning,SceneState scene,long now) {
        currentEpisode=null;
        String fallback=NavigationGuidance.obstacleKey(warning,scene,now);
        SceneState.ObjectState selected=NavigationGuidance.selected(scene,now);
        if(selected==null || selected.track.direction!=Direction.CENTER || fallback.isEmpty())return fallback;
        TrackedObject track=selected.track;
        String label=track.detection.label.toLowerCase(java.util.Locale.ROOT);
        String identity=track.id+":"+label;
        episodes.entrySet().removeIf(e->now<e.getValue().lastSeen || now-e.getValue().lastSeen>=STATIONARY_REPEAT_MS);
        Episode episode=episodes.get(identity);
        if(episode==null) {
            // Bridge a brief ID handoff only when the previous track is absent.
            // Simultaneous same-class objects must remain separate episodes.
            for(Episode old:episodes.values()) {
                if(!old.label.equals(label) || old.direction!=track.direction
                        || now-old.lastSeen>ID_HANDOFF_MS || old.box==null
                        || track.detection.box==null || old.box.iou(track.detection.box)<.2f)continue;
                boolean stillPresent=false;
                for(SceneState.ObjectState o:scene.objects)
                    if(o!=null && o.track!=null && o.track.id==old.trackId)stillPresent=true;
                if(!stillPresent && (episode==null || old.id<episode.id))episode=old;
            }
            if(episode==null) {episode=new Episode();episode.id=nextEpisode++;}
            Episode handoff=episode;
            episodes.entrySet().removeIf(e->e.getValue()==handoff);
            episodes.put(identity,episode);
        }
        episode.trackId=track.id;episode.label=label;episode.direction=track.direction;
        episode.box=track.detection.box;episode.lastSeen=now;
        SceneState.Risk risk=SceneRisk.evaluate(track,selected.depth,selected.centerOverlap,scene.stable,now);
        currentEpisode=episode;
        return "episode:"+episode.id+":"+risk;
    }
    /** Optional advice for an accepted, still-confirmed center episode. Never consumes on rejection. */
    public boolean deliverScanAdvice(SceneState scene,long now,boolean busy,boolean narrationReady,
            long lastLocal,long lastGemini,CameraWarningSpeechPolicy.Speaker speaker) {
        if(pendingScan==null || pendingScan.scanAdvised || now<scanCautionAt
                || now-scanCautionAt>30000 || busy || narrationReady
                || now-lastLocal<=8000 || now-lastGemini<=10000)return false;
        SceneState.ObjectState object=NavigationGuidance.selected(scene,now);
        if(object==null || object.track.direction!=Direction.CENTER)return false;
        String warning=NavigationGuidance.warning(object);
        // A new or escalated warning always has precedence, even if TTS rejected it.
        if(maySpeakWarning(warning,scene,now) || currentEpisode!=pendingScan)return false;
        if(!speaker.speak(SCAN_ADVICE,AlertPriority.INFO))return false;
        pendingScan.scanAdvised=true;
        return true;
    }
    public boolean maySpeakObject(String observation,long now) {
        if(observation==null || observation.trim().isEmpty() || now<0)return false;
        Long at=objectSpeech.get(observation);
        if(at==null || now<at)return true;
        long elapsed=now-at;
        return elapsed>=STATIONARY_REPEAT_MS
            || (recentMotion(now) && elapsed>=MOVING_REPEAT_MIN_MS);
    }
    public void objectSpoken(String observation,long now) {
        if(observation!=null && !observation.trim().isEmpty() && now>=0)
            objectSpeech.put(observation,now);
    }
    public void reset() {
        lastWarningAt=-1;lastMotionAt=-1;lastWarning="";lastObstacleKey="";
        objectSpeech.clear();warningSpeech.clear();episodes.clear();nextEpisode=1;
        currentEpisode=null;pendingScan=null;scanCautionAt=-1;
    }
}
