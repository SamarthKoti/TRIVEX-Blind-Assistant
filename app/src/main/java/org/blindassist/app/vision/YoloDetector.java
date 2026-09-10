package org.blindassist.app.vision;

import android.content.Context;
import android.graphics.*;
import ai.onnxruntime.*;
import org.blindassist.core.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Owns the native ONNX session. Use one analysis executor; close after inference finishes. */
public final class YoloDetector implements AutoCloseable {
    public static final String MODEL_NAME = "YOLO26 Nano / COCO / CPU";
    private static final int SIZE = 640;
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final String inputName;
    private final YoloDecoder decoder;
    private final Bitmap resized = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
    private final Canvas canvas = new Canvas(resized);
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int[] pixels = new int[SIZE * SIZE];
    private final FloatBuffer input = ByteBuffer.allocateDirect(3 * SIZE * SIZE * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer();
    private boolean closed;

    public YoloDetector(Context context) throws IOException, OrtException {
        List<String> labels = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("models/coco-labels.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) if (!line.trim().isEmpty()) labels.add(line.trim());
        }
        if (labels.size() != 80) throw new IOException("Expected the 80 COCO class labels.");
        decoder = new YoloDecoder(labels);
        byte[] bytes;
        try (InputStream source = context.getAssets().open("models/yolo26n.onnx");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int n;
            while ((n = source.read(buffer)) != -1) output.write(buffer, 0, n);
            bytes = output.toByteArray();
        } catch (IOException error) {
            resized.recycle();
            throw new IOException("The offline YOLO model is missing. Prepare the model and rebuild the app.", error);
        }
        OrtSession opened;
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            opened = environment.createSession(bytes, options);
        }
        try {
            if (opened.getInputInfo().size() != 1 || opened.getOutputInfo().size() != 1)
                throw new IOException("Expected one YOLO input and one output.");
            TensorInfo info = (TensorInfo) opened.getInputInfo().values().iterator().next().getInfo();
            if (info.type != OnnxJavaType.FLOAT || !Arrays.equals(info.getShape(), new long[]{1,3,SIZE,SIZE}))
                throw new IOException("Expected float32 RGB model input [1,3,640,640].");
        } catch (IOException | RuntimeException | OrtException error) {
            opened.close(); resized.recycle(); throw error;
        }
        session = opened;
        inputName = session.getInputNames().iterator().next();
    }

    public synchronized List<Detection> detect(Bitmap bitmap) throws OrtException {
        if (closed) throw new IllegalStateException("Detector has been closed.");
        LetterboxTransform transform = LetterboxTransform.forImage(bitmap.getWidth(), bitmap.getHeight(), SIZE);
        canvas.drawColor(Color.rgb(114,114,114));
        canvas.drawBitmap(bitmap, null, new Rect(transform.padLeft, transform.padTop,
            transform.padLeft + transform.resizedWidth, transform.padTop + transform.resizedHeight), paint);
        resized.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);
        input.clear();
        for (int shift = 16; shift >= 0; shift -= 8)
            for (int pixel : pixels) input.put(((pixel >> shift) & 255) / 255f);
        input.flip();
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, input, new long[]{1,3,SIZE,SIZE});
             OrtSession.Result result = session.run(Collections.singletonMap(inputName, tensor))) {
            if (!(result.get(0) instanceof OnnxTensor)) throw new IllegalStateException("YOLO output is not a tensor.");
            OnnxTensor output = (OnnxTensor) result.get(0);
            FloatBuffer buffer = output.getFloatBuffer();
            if (buffer == null) throw new IllegalStateException("YOLO output is not float32.");
            float[] values = new float[buffer.remaining()];
            buffer.get(values);
            return decoder.decode(values, output.getInfo().getShape(), transform);
        }
    }
    @Override public synchronized void close() throws OrtException {
        if (closed) return;
        closed = true;
        try { session.close(); } finally { resized.recycle(); }
        // The process-wide OrtEnvironment may be shared by future OCR/depth sessions.
    }
}

