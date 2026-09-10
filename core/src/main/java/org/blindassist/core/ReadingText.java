package org.blindassist.core;

/** Bounded speech for a requested still-image reading, with explicit truncation. */
public final class ReadingText {
    private ReadingText() {}
    public static String forSpeech(String text) {
        String clean = text == null ? "" : text.replaceAll("[\\p{Z}\\s]+", " ").trim();
        if (clean.isEmpty()) return "No readable text found. Try better lighting or move the camera closer.";
        final int limit = 1200;
        if (clean.length() <= limit) return "Captured text. " + clean;
        int end = clean.lastIndexOf(' ', limit);
        if (end < limit / 2) end = limit;
        if (Character.isHighSurrogate(clean.charAt(end - 1))) end--;
        return "Captured text. " + clean.substring(0,end) + ". Reading shortened. Capture a smaller section to continue.";
    }
}
