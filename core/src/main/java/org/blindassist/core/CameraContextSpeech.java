package org.blindassist.core;

/** Freshness and repetition policy for optional camera context speech. */
public final class CameraContextSpeech {
    private CameraContextSpeech() { }
    public static boolean eligible(String text,long capturedAt,long now,String previous,long spokenAt) {
        return text!=null && !text.trim().isEmpty() && text.length()<=300
            && !text.trim().matches("(?i)SKIP[.!]?")
            && now>=capturedAt && now-capturedAt<=15000
            && (spokenAt==0 || now-spokenAt>=3000)
            && !text.trim().equalsIgnoreCase(previous.trim());
    }
}
