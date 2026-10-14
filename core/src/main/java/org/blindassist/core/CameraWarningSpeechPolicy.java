package org.blindassist.core;

/**
 * Camera-only speech arbitration. Routine uncertainty should not cut off an
 * already playing observation. A confirmed obstacle warning retains its
 * ability to interrupt narration. This policy NEVER infers walking clearance.
 */
public final class CameraWarningSpeechPolicy {
    private CameraWarningSpeechPolicy() { }

    public static boolean maySpeakNow(String warning, boolean speechBusy) {
        if (warning == null || warning.trim().isEmpty()) return false;
        return !speechBusy || (!NavigationGuidance.UNCLEAR.equals(warning) && !isSideObservation(warning));
    }

    public static boolean isSideObservation(String message) {
        return message!=null && (message.endsWith("on the left of the camera view.")
            || message.endsWith("on the right of the camera view."));
    }

    @FunctionalInterface
    public interface Speaker { boolean speak(String text,AlertPriority priority); }

    /** One informational object stream for motion and fallback camera observations. */
    public static boolean deliverObservation(TrackedObject object,long now,boolean busy,
            long lastLocal,long lastGemini,CameraSpeechQuietPolicy quiet,Speaker speaker) {
        if(object==null || object.detection==null || object.detection.box==null
                || !object.detection.box.isValid() || object.direction==null
                || object.detection.label==null || object.detection.label.trim().isEmpty()
                || !Float.isFinite(object.detection.confidence) || object.detection.confidence<.8f
                || object.detection.confidence>1 || object.seenCount<2
                || object.lastSeenMs<0 || now<object.lastSeenMs || now-object.lastSeenMs>700
                || busy || now-lastLocal<=8000 || now-lastGemini<=10000)return false;
        String message=NavigationGuidance.observation(object);
        if(!quiet.maySpeakObject(message,now) || !speaker.speak(message,AlertPriority.INFO))return false;
        quiet.objectSpoken(message,now);return true;
    }

    /** Shared by both MainActivity warning paths; only accepted speech consumes a cooldown. */
    public static boolean deliver(String message,SceneState scene,long now,boolean busy,
            long lastLocal,long lastGemini,CameraSpeechQuietPolicy quiet,Speaker speaker) {
        if(!maySpeakNow(message,busy))return false;
        boolean side=isSideObservation(message);
        if(side) {
            // Match the existing low-priority camera observation pauses.
            if(now-lastLocal<=8000 || now-lastGemini<=10000 || !quiet.maySpeakObject(message,now))return false;
        } else if(!quiet.maySpeakWarning(message,scene,now))return false;
        if(!speaker.speak(message,side?AlertPriority.INFO:AlertPriority.CAUTION))return false;
        if(side)quiet.objectSpoken(message,now);
        else quiet.warningSpoken(message,scene,now);
        return true;
    }
}
