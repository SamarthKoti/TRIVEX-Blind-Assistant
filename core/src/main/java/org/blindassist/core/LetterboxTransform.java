package org.blindassist.core;
/** Reverses resize/padding using the actual rounded pixel geometry. */
public final class LetterboxTransform {
    public final int inputSize, resizedWidth, resizedHeight, padLeft, padTop;
    private LetterboxTransform(int size, int width, int height) {
        inputSize = size; resizedWidth = width; resizedHeight = height;
        padLeft = (size - width) / 2; padTop = (size - height) / 2;
    }
    public static LetterboxTransform forImage(int width, int height, int size) {
        if (width <= 0 || height <= 0 || size <= 0) throw new IllegalArgumentException("Invalid image dimensions");
        double scale = Math.min((double) size / width, (double) size / height);
        return new LetterboxTransform(size, Math.max(1, Math.min(size, (int)Math.round(width * scale))),
            Math.max(1, Math.min(size, (int)Math.round(height * scale))));
    }
    public Box restore(float left, float top, float right, float bottom) {
        if (!Float.isFinite(left) || !Float.isFinite(top) || !Float.isFinite(right)
            || !Float.isFinite(bottom) || right <= left || bottom <= top) return null;
        Box box = new Box(clamp((left - padLeft) / resizedWidth), clamp((top - padTop) / resizedHeight),
            clamp((right - padLeft) / resizedWidth), clamp((bottom - padTop) / resizedHeight));
        return box.isValid() ? box : null;
    }
    private static float clamp(float value) { return Math.max(0, Math.min(1, value)); }
}

