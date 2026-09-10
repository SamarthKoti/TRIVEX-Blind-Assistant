package org.blindassist.core;
import java.util.Locale;

/** Accept complete, explicit commands only; partials and embedded phrases do not activate. */
public final class CameraVoiceCommand {
    private CameraVoiceCommand() {}
    public static boolean accepts(String text, double lowestWordConfidence, boolean complete) {
        if (!complete || text == null || !Double.isFinite(lowestWordConfidence)
                || lowestWordConfidence < .75 || lowestWordConfidence > 1) return false;
        String normalized = text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return normalized.equals("open camera") || normalized.equals("start camera");
    }
}
