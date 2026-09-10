package org.blindassist.core;
import java.util.*;

/** YOLO COCO raw [1,84,N]/[1,N,84] or end-to-end [1,N,6] float32 outputs. */
public final class YoloDecoder {
    private final List<String> labels;
    private static final float CONFIDENCE = .4f, NMS_IOU = .45f;
    public YoloDecoder(List<String> labels) {
        if (labels == null || labels.size() < 3 || new HashSet<>(labels).size() != labels.size())
            throw new IllegalArgumentException("Unique class labels required");
        for (String label : labels) if (label == null || label.trim().isEmpty())
            throw new IllegalArgumentException("Empty class label");
        this.labels = new ArrayList<>(labels);
    }
    public List<Detection> decode(float[] values, long[] shape, LetterboxTransform transform) {
        if (shape.length != 3 || shape[0] != 1 || shape[1] <= 0 || shape[2] <= 0
            || shape[1] > 100000 || shape[2] > 100000 || shape[1] * shape[2] != values.length)
            throw new IllegalArgumentException("Invalid YOLO output tensor shape");
        boolean endToEnd = shape[2] == 6;
        int attributes = labels.size() + 4;
        boolean channelsFirst = shape[1] == attributes;
        if (!endToEnd && !channelsFirst && shape[2] != attributes)
            throw new IllegalArgumentException("Expected a COCO detection output, got " + Arrays.toString(shape));
        int count = (int)(endToEnd ? shape[1] : channelsFirst ? shape[2] : shape[1]);
        List<Detection> candidates = new ArrayList<>();
        for (int row = 0; row < count; row++) {
            int label = -1;
            float score = CONFIDENCE;
            Box box;
            if (endToEnd) {
                int start = row * 6;
                score = values[start + 4];
                float classValue = values[start + 5];
                if (!validScore(score) || !Float.isFinite(classValue) || classValue < 0 || classValue >= labels.size()) continue;
                label = Math.round(classValue);
                if (label >= labels.size() || Math.abs(classValue - label) > .001f) continue;
                box = transform.restore(values[start], values[start + 1], values[start + 2], values[start + 3]);
            } else {
                for (int c = 0; c < labels.size(); c++) {
                    float s = get(values, row, c + 4, count, attributes, channelsFirst);
                    if (validScore(s) && s >= score) { label = c; score = s; }
                }
                if (label < 0) continue;
                float cx = get(values,row,0,count,attributes,channelsFirst);
                float cy = get(values,row,1,count,attributes,channelsFirst);
                float w = get(values,row,2,count,attributes,channelsFirst);
                float h = get(values,row,3,count,attributes,channelsFirst);
                if (!Float.isFinite(w) || !Float.isFinite(h) || w <= 0 || h <= 0) continue;
                box = transform.restore(cx-w/2, cy-h/2, cx+w/2, cy+h/2);
            }
            if (box != null) candidates.add(new Detection(labels.get(label), score, box));
        }
        candidates.sort(Comparator.comparingDouble(d -> -d.confidence));
        List<Detection> selected = new ArrayList<>();
        int limit = Math.min(candidates.size(), 1000);
        for (int i = 0; i < limit; i++) {
            Detection candidate = candidates.get(i);
            boolean overlaps = false;
            if (!endToEnd) for (Detection existing : selected)
                if (existing.label.equals(candidate.label) && existing.box.iou(candidate.box) > NMS_IOU) {
                    overlaps = true; break;
                }
            if (!overlaps) selected.add(candidate);
            if (selected.size() == 30) break;
        }
        return selected;
    }
    private static float get(float[] v,int row,int channel,int count,int attributes,boolean first) {
        return v[first ? channel*count+row : row*attributes+channel];
    }
    private static boolean validScore(float score) { return Float.isFinite(score) && score >= CONFIDENCE && score <= 1; }
}

