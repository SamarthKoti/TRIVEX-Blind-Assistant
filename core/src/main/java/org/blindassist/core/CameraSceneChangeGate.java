package org.blindassist.core;

/** Conservative image-change filter for OPTIONAL Gemini narration only.
 * Never used for object detection, obstacle alerts or path-safety decisions. */
public final class CameraSceneChangeGate {
    private static final int MIN_CHANGED_SAMPLES=8; // 8 of 64 coarse image pixels
    private static final int RGB_SUM_THRESHOLD=96;
    private CameraSceneChangeGate() { }
    public static boolean meaningfullyChanged(int[] previous,int[] current) {
        if(current==null || current.length==0)return false;
        if(previous==null || previous.length!=current.length)return true;
        int changed=0;
        int required=Math.max(1,Math.min(current.length,MIN_CHANGED_SAMPLES));
        for(int i=0;i<current.length;i++) {
            int old=previous[i],now=current[i];
            int difference=Math.abs((old>>>16&255)-(now>>>16&255))
                +Math.abs((old>>>8&255)-(now>>>8&255))
                +Math.abs((old&255)-(now&255));
            if(difference>=RGB_SUM_THRESHOLD && ++changed>=required)return true;
        }
        return false;
    }
}
