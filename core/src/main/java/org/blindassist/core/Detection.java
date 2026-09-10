package org.blindassist.core;
public final class Detection {
    public final String label;
    public final float confidence;
    public final Box box;
    public Detection(String label, float confidence, Box box) {
        this.label = label; this.confidence = confidence; this.box = box;
    }
}

