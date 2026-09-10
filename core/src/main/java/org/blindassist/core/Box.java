package org.blindassist.core;

/** Immutable coordinates normalized to the upright camera image, not a walking route. */
public final class Box {
    public final float left, top, right, bottom;
    public Box(float left, float top, float right, float bottom) {
        this.left = left; this.top = top; this.right = right; this.bottom = bottom;
    }
    public float centerX() { return (left + right) / 2f; }
    public boolean isValid() {
        return Float.isFinite(left) && Float.isFinite(top) && Float.isFinite(right)
            && Float.isFinite(bottom) && left >= 0 && top >= 0 && right <= 1
            && bottom <= 1 && right > left && bottom > top;
    }
    public float area() { return isValid() ? (right - left) * (bottom - top) : 0f; }
    public float iou(Box other) {
        if (!isValid() || !other.isValid()) return 0;
        float overlap = Math.max(0, Math.min(right, other.right) - Math.max(left, other.left))
            * Math.max(0, Math.min(bottom, other.bottom) - Math.max(top, other.top));
        float union = area() + other.area() - overlap;
        return union > 0 ? overlap / union : 0;
    }
}

