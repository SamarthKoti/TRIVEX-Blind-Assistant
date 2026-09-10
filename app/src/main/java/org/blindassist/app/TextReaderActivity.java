package org.blindassist.app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.*;
import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;
import org.blindassist.app.vision.OfflineTextReader;
import org.blindassist.app.audio.OfflineVoiceActivator;
import android.content.Intent;
import org.blindassist.app.audio.SpeechOutput;
import org.blindassist.core.*;

/** Dedicated still-image reader. No frames/text are saved or sent to a service. */
public final class TextReaderActivity extends AppCompatActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private PreviewView preview;
    private TextView status, text;
    private MaterialButton capture;
    private ProcessCameraProvider provider;
    private ImageCapture imageCapture;
    private Preview boundPreview;
    private OfflineTextReader recognizer;
    private OfflineVoiceActivator voice;
    private AppPreferences preferences;
    private boolean autoReading=true;
    private String previousText=null;
    private final Runnable autoScan=new Runnable() {
        @Override public void run() {
            if(!active || destroyed || !autoReading)return;
            if(!busy && !speech.isSpeaking() && !speech.isReading())captureText();
            else main.postDelayed(this,1000);
        }
    };
    private SpeechOutput speech;
    private boolean active, destroyed, busy, recognizing;
    private boolean binding;
    private long generation;
    private final ActivityResultLauncher<String> permission = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), granted -> {
            if (granted && active) bindCamera();
            else show("Camera permission is needed. Allow it in Android app settings, then reopen this screen.");
        });

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_text_reader);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.readerRoot), (view,insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });
        preview = findViewById(R.id.readerPreview);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        status = findViewById(R.id.readerStatus); text = findViewById(R.id.readerText);
        capture = findViewById(R.id.readerCapture); capture.setEnabled(false);
        preferences=new AppPreferences(this);
        recognizer = new OfflineTextReader(this);
        voice=new OfflineVoiceActivator(this,new OfflineVoiceActivator.Listener() {
            @Override public void onState(String message) { }
            @Override public void onProblem(String message) { show(message); }
            @Override public void onCommand(String command) {
                AssistantCommand parsed=AssistantCommand.parse(command);
                if(parsed.kind==AssistantCommand.Kind.CANCEL) {
                    autoReading=false; generation++; speech.stop(); show("Reading paused. Say open reading mode to resume.");
                } else if(parsed.kind==AssistantCommand.Kind.READING) {
                    previousText=null; autoReading=true; main.post(autoScan);
                } else if(parsed.kind!=AssistantCommand.Kind.NONE) {
                    autoReading=false;speech.stop();voice.setActive(false);
                    voice.whenStopped(() -> { if(!destroyed) { setResult(RESULT_OK,new Intent().putExtra("command",command));finish(); } });
                }
            }
        });
        speech = new SpeechOutput(this, new SpeechOutput.Listener() {
            @Override public void onProblem(String message) {
                if (message != null) show(message);
            }
            @Override public void onSpoken(String value) { /* Recognized text is shown separately. */ }
            @Override public void onActivity(boolean speaking) { if(voice!=null)voice.setPaused(speaking); }
        });
        capture.setOnClickListener(v -> { autoReading=true; previousText=null; captureText(); });
        findViewById(R.id.readerStop).setOnClickListener(v -> {
            // Also invalidate a pending result so Stop cannot be followed by delayed speech.
            autoReading=false;
            if (busy) generation++;
            speech.stop(); show("Speech stopped. Tap Capture and read for a new reading.");
        });
        findViewById(R.id.readerBack).setOnClickListener(v -> finish());
    }

    @Override protected void onStart() {
        super.onStart(); active = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            bindCamera();
        else permission.launch(Manifest.permission.CAMERA);
    }

    private void bindCamera() {
        if(binding || imageCapture!=null)return;
        binding=true;
        final long session = ++generation;
        show("Starting reading camera"); capture.setEnabled(false);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (!active || destroyed || generation != session) return;
            try {
                provider = future.get();
                int rotation = preview.getDisplay() == null ? Surface.ROTATION_0 : preview.getDisplay().getRotation();
                Preview cameraPreview = new Preview.Builder().setTargetRotation(rotation).build();
                cameraPreview.setSurfaceProvider(preview.getSurfaceProvider());
                androidx.camera.core.resolutionselector.ResolutionSelector resolution=new androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(new androidx.camera.core.resolutionselector.ResolutionStrategy(new android.util.Size(1600,1200),androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build();
                imageCapture = new ImageCapture.Builder().setResolutionSelector(resolution).setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                if(boundPreview!=null)provider.unbind(boundPreview);
                provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,cameraPreview,imageCapture);
                boundPreview=cameraPreview;binding=false;
                capture.setEnabled(!busy); show("Reading mode. Hold still. Listening pauses during each spoken section and resumes between sections.");
                main.postDelayed(autoScan,1500);
                if(getSharedPreferences("accessibility",MODE_PRIVATE).getBoolean("voiceEnabled",false)
                    && ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)voice.setActive(true);
            } catch (Exception error) { binding=false;imageCapture=null;show("Reading camera unavailable: "+error.getMessage()); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureText() {
        if (!active || destroyed || busy || imageCapture == null) return;
        busy = true; capture.setEnabled(false); speech.stop();
        final long request = ++generation;
        text.setText(R.string.reader_empty); show("Capturing text. Hold still.");
        Runnable deadline = () -> {
            if (active && request == generation && busy) {
                generation++; autoReading=false;
                show("Reading took too long. Wait for completion, then tap Capture and read to retry.");
            }
        };
        main.postDelayed(deadline,15000);
        imageCapture.takePicture(ContextCompat.getMainExecutor(this), new ImageCapture.OnImageCapturedCallback() {
            @Override public void onCaptureSuccess(@NonNull ImageProxy image) {
                if (!active || destroyed || request != generation) {
                    image.close(); complete(deadline); return;
                }
                Bitmap bitmap;
                int rotation = image.getImageInfo().getRotationDegrees();
                try { bitmap = image.toBitmap(); }
                catch (Exception error) { image.close(); fail(request,deadline); return; }
                image.close();
                show("Reading captured photo"); recognizing = true;
                try {
                    recognizer.process(bitmap,rotation,preferences.language(), (recognized,error) -> {
                            bitmap.recycle(); recognizing = false;
                            if (active && !destroyed && request == generation) {
                                if (error==null) {
                                    text.setText(recognized.isEmpty() ? "No readable text found" : recognized);
                                    show(recognized.length()>12000 ? "Reading first 12,000 characters. Capture a smaller section for the remainder." : "Reading captured text. New text will be scanned after speech finishes.");
                                    if(!recognized.equals(previousText)) {
                                        boolean started=recognized.isEmpty()?speech.speak(LanguageText.noText(preferences.language()),AlertPriority.INFO,true):speech.readDocument(recognized);
                                        if(started)previousText=recognized;
                                    }
                                } else show("Reading failed: "+(error.getMessage()==null?"try clearer text":error.getMessage()));
                            }
                            complete(deadline);
                        });
                } catch (Exception error) {
                    bitmap.recycle(); recognizing = false; fail(request,deadline);
                }
            }
            @Override public void onError(@NonNull ImageCaptureException error) { fail(request,deadline); }
        });
    }

    private void fail(long request, Runnable deadline) {
        if (active && request == generation) show("Could not capture or read text. Try again.");
        complete(deadline);
    }
    private void complete(Runnable deadline) {
        main.removeCallbacks(deadline); busy = false;
        if (destroyed) { if (recognizer != null) { recognizer.close(); recognizer = null; } }
        else capture.setEnabled(active && imageCapture != null);
        if(active && autoReading) { main.removeCallbacks(autoScan); main.postDelayed(autoScan,3000); }
    }
    private void show(String message) { if (!destroyed && status != null) status.setText(message); }
    @Override protected void onStop() {
        active = false; binding=false; generation++; speech.stop(); main.removeCallbacksAndMessages(null);
        if(voice!=null)voice.setActive(false);
        capture.setEnabled(false);
        if(provider!=null) { if(imageCapture!=null)provider.unbind(imageCapture);if(boundPreview!=null)provider.unbind(boundPreview); }
        imageCapture=null;boundPreview=null;
        super.onStop();
    }
    @Override protected void onDestroy() {
        destroyed = true; speech.close();
        if(voice!=null)voice.close();
        // A pending recognition owns its bitmap until its task completes.
        if (!recognizing && recognizer != null) { recognizer.close(); recognizer = null; }
        super.onDestroy();
    }
}
