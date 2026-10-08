package org.blindassist.app.vision;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import org.blindassist.core.Detection;
import java.util.List;

/** KEEP_ONLY_LATEST + one executor prevents an accumulating queue of old frames. */
public final class CameraAnalyzer implements ImageAnalysis.Analyzer {
    public interface Listener {
        /** admittedAt is processing-admission time, not the camera exposure timestamp. */
        void onResult(List<Detection> detections, long inferenceMs, long admittedAt);
        void onError(Exception error);
        /** Borrowed upright bitmap; optional consumers must copy before returning. */
        default void onFrame(Bitmap frame, long capturedAt) { }
        default void onQuality(org.blindassist.core.FrameQuality quality,long capturedAt) { }
    }
    private final FrameQualitySampler quality=new FrameQualitySampler();
    private final YoloDetector detector;
    private final Listener listener;
    private long lastStart = -1, lastSensorTimestamp = Long.MIN_VALUE;
    private boolean failed;
    public CameraAnalyzer(YoloDetector detector, Listener listener) {
        this.detector = detector; this.listener = listener;
    }
    @Override public void analyze(@NonNull ImageProxy image) {
        Bitmap original = null, upright = null;
        try {
            if (failed) return;
            long now = SystemClock.elapsedRealtime(), sensor = image.getImageInfo().getTimestamp();
            if (sensor <= lastSensorTimestamp || (lastStart >= 0 && now - lastStart < 125)) return;
            lastStart = now; lastSensorTimestamp = sensor;
            original = image.toBitmap();
            int rotation = image.getImageInfo().getRotationDegrees();
            if (rotation == 0) upright = original;
            else {
                Matrix matrix = new Matrix(); matrix.postRotate(rotation);
                upright = Bitmap.createBitmap(original,0,0,original.getWidth(),original.getHeight(),matrix,true);
            }
            listener.onQuality(quality.sample(upright),now);
            // Offer a fresh frame before synchronous YOLO can age it beyond the admission limit.
            try { listener.onFrame(upright, now); }
            catch (RuntimeException error) {
                if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexGemini","Frame handoff failed: "+error.getClass().getSimpleName());
            }
            long inferenceStart = SystemClock.elapsedRealtime();
            List<Detection> detections = detector.detect(upright);
            listener.onResult(detections, SystemClock.elapsedRealtime() - inferenceStart, now);
        } catch (Exception error) {
            if (!failed) { failed = true; listener.onError(error); }
        } finally {
            if (upright != null && upright != original) upright.recycle();
            if (original != null) original.recycle();
            image.close();
        }
    }
}
