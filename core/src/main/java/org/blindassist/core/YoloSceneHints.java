package org.blindassist.core;

import java.util.LinkedHashSet;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;

/** Tentative camera-image labels for Gemini, never walking-space evidence. */
public final class YoloSceneHints {
    private YoloSceneHints() { }
    private static final long MAX_AGE_MS=700;
    private static final int MAX_HINTS=3;
    // Only the fixed detector catalog can become model context, never arbitrary strings.
    private static final Set<String> APPROVED=new HashSet<>(Arrays.asList((
        "person|bicycle|car|motorcycle|airplane|bus|train|truck|boat|traffic light|" +
        "fire hydrant|stop sign|parking meter|bench|bird|cat|dog|horse|sheep|cow|elephant|" +
        "bear|zebra|giraffe|backpack|umbrella|handbag|tie|suitcase|frisbee|skis|snowboard|" +
        "sports ball|kite|baseball bat|baseball glove|skateboard|surfboard|tennis racket|" +
        "bottle|wine glass|cup|fork|knife|spoon|bowl|banana|apple|sandwich|orange|" +
        "broccoli|carrot|hot dog|pizza|donut|cake|chair|couch|potted plant|bed|dining table|" +
        "toilet|tv|laptop|mouse|remote|keyboard|cell phone|microwave|oven|toaster|sink|" +
        "refrigerator|book|clock|vase|scissors|teddy bear|hair drier|toothbrush"
    ).split("\\|")));

    /** Use only recent multi-frame object observations. No pixels or inferred depth. */
    public static String fromTracks(List<TrackedObject> objects,long now) {
        if(objects==null || now<0)return "";
        LinkedHashSet<String> hints=new LinkedHashSet<>();
        for(TrackedObject object:objects) {
            if(object==null || object.detection==null || object.direction==null
                || object.seenCount<2 || object.lastSeenMs>now
                || now-object.lastSeenMs>MAX_AGE_MS
                || !Float.isFinite(object.detection.confidence)
                || object.detection.confidence<.5f || object.detection.confidence>1f)
                continue;
            String label=object.detection.label;
            if(label==null || !label.matches("[a-zA-Z][a-zA-Z ]{0,39}"))continue;
            label=label.toLowerCase(Locale.ROOT);
            if(!APPROVED.contains(label))continue;
            String direction=object.direction==Direction.CENTER ? "image center"
                : object.direction==Direction.LEFT ? "image left" : "image right";
            hints.add(label+" at "+direction);
            if(hints.size()>=MAX_HINTS)break;
        }
        return String.join("; ",hints);
    }
}
