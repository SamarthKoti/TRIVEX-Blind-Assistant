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
    private enum Source { LIVE_VIDEO, SNAPSHOT }
    private Source source=Source.LIVE_VIDEO;
    private boolean snapshotRequested, readWhenReady;
    private String detectedText="";
    private final ReadingStability stability=new ReadingStability();
    private android.widget.ImageView snapshotImage;
    private Bitmap frozenImage;
    private final Runnable autoScan=new Runnable() {
        @Override public void run() {
            if(!active || destroyed || !autoReading || (source==Source.SNAPSHOT && !snapshotRequested))return;
            if(!busy)captureText();
            else main.postDelayed(this,250);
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
        if(state!=null) {
            source=Source.valueOf(state.getString("source",Source.LIVE_VIDEO.name()));
            detectedText=state.getString("detectedText","");
        }
        findViewById(R.id.readerRoot).setBackground(new org.blindassist.app.ui.AuroraDrawable());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.readerRoot), (view,insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets;
        });
        preview = findViewById(R.id.readerPreview);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        preview.post(() -> {
            ViewGroup.LayoutParams layout=findViewById(R.id.readerCameraFrame).getLayoutParams();
            layout.height=Math.min(preview.getWidth()*4/3,(int)(getResources().getDisplayMetrics().heightPixels*.62f));
            findViewById(R.id.readerCameraFrame).setLayoutParams(layout);
        });
        preview.setBackground(new org.blindassist.app.ui.GlassDrawable(getResources().getDisplayMetrics().density,20,false));
        preview.setClipToOutline(true);
        snapshotImage=findViewById(R.id.readerSnapshotImage);
        status = findViewById(R.id.readerStatus); text = findViewById(R.id.readerText);
        text.setBackground(new org.blindassist.app.ui.GlassDrawable(getResources().getDisplayMetrics().density,20,false));
        int textPadding=(int)(16*getResources().getDisplayMetrics().density);
        text.setPadding(textPadding,textPadding,textPadding,textPadding);
        if(!detectedText.isEmpty())text.setText(detectedText);
        capture = findViewById(R.id.readerCapture); capture.setEnabled(false);
        preferences=new AppPreferences(this);
        recognizer = new OfflineTextReader(this);
        voice=new OfflineVoiceActivator(this,new OfflineVoiceActivator.Listener() {
            @Override public void onState(String message) { }
            @Override public void onProblem(String message) { show(message); }
            @Override public void onCommand(String command) {
                AssistantCommand parsed=AssistantCommand.parse(command);
                if(speech.isSpeaking() && parsed.kind!=AssistantCommand.Kind.STOP_READING
                    && parsed.kind!=AssistantCommand.Kind.BACK_HOME && parsed.kind!=AssistantCommand.Kind.SNAPSHOT && parsed.kind!=AssistantCommand.Kind.START_READING)return;
                if(parsed.kind==AssistantCommand.Kind.STOP_READING_MODE)return;
                if(parsed.kind==AssistantCommand.Kind.BACK_HOME) {
                    backToHome();
                } else if(parsed.kind==AssistantCommand.Kind.STOP_READING || parsed.kind==AssistantCommand.Kind.CANCEL) {
                    stopReading();
                } else if(parsed.kind==AssistantCommand.Kind.START_READING) {
                    startReading();
                } else if(parsed.kind==AssistantCommand.Kind.SNAPSHOT) {
                    takeSnapshot();
                } else if(parsed.kind==AssistantCommand.Kind.READING) {
                    stopReading(); bindCamera();
                } else if(parsed.kind!=AssistantCommand.Kind.NONE) {
                    leaveReader(command);
                }
            }
        });
        voice.setReadingControls(true);
        speech = new SpeechOutput(this, new SpeechOutput.Listener() {
            @Override public void onProblem(String message) {
                if (message != null) show(message);
            }
            @Override public void onSpoken(String value) { if(voice!=null)voice.setOutputText(value); }
            @Override public void onActivity(boolean speaking) { if(voice!=null){voice.setPaused(false);voice.setOutputSpeaking(speaking);} }
        });
        capture.setOnClickListener(v -> takeSnapshot());
        findViewById(R.id.readerStart).setOnClickListener(v -> startReading());
        findViewById(R.id.readerStop).setOnClickListener(v -> stopReading());
        findViewById(R.id.readerBack).setOnClickListener(v -> backToHome());
    }

    @Override protected void onStart() {
        super.onStart(); active = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            { if(autoReading)bindCamera(); }
        else permission.launch(Manifest.permission.CAMERA);
        if(getSharedPreferences("accessibility",MODE_PRIVATE).getBoolean("voiceEnabled",false)
            && ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)voice.setActive(true);
        if(!autoReading)show("Reading stopped. Say open reading mode to resume.");
    }
    private void backToHome() { leaveReader(null); }
    private void leaveReader(String command) {
        stopReading();speech.stop();autoReading=false;generation++;binding=false;
        detectedText="";stability.clear();snapshotRequested=false;
        main.removeCallbacks(autoScan);recognizer.cancel();voice.setActive(false);
        if(provider!=null) {
            if(imageCapture!=null)provider.unbind(imageCapture);
            if(boundPreview!=null)provider.unbind(boundPreview);
        }
        imageCapture=null;boundPreview=null;
        voice.whenStopped(() -> recognizer.whenIdle(() -> {
            if(!destroyed) { if(command!=null)setResult(RESULT_OK,new Intent().putExtra("command",command));finish(); }
        }));
    }
    private void stopReading() {
        readWhenReady=false;
        speech.pauseDocument();
        show("Reading paused. Say start reading to resume.");
    }
    private void startReading() {
        if(speech.isReading())return;
        if((detectedText.isEmpty() && speech.readingPosition()==0) || snapshotRequested) {
            readWhenReady=true;
            show("Waiting for readable text.");
        } else {
            readWhenReady=false;
            speech.readResumableDocument(detectedText);
        }
    }
    private void takeSnapshot() {
        if(imageCapture==null || snapshotRequested)return;
        stopReading();speech.stop();
        snapshotRequested=true;capture.setEnabled(false);
        main.removeCallbacks(autoScan);
        // Let the single in-flight capture finish; its live result is ignored.
        if(!busy)captureText();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("source",source.name());
        state.putString("detectedText",detectedText);
        super.onSaveInstanceState(state);
    }

    private void bindCamera() {
        if(!active || !autoReading || binding || imageCapture!=null)return;
        binding=true;
        final long session = ++generation;
        show("Starting reading camera"); capture.setEnabled(false);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (!active || destroyed || generation != session) return;
            try {
                provider = future.get();
                int rotation = preview.getDisplay() == null ? Surface.ROTATION_0 : preview.getDisplay().getRotation();
                Preview cameraPreview = new Preview.Builder().setTargetRotation(rotation).setResolutionSelector(new androidx.camera.core.resolutionselector.ResolutionSelector.Builder().setAspectRatioStrategy(androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build()).build();
                cameraPreview.setSurfaceProvider(preview.getSurfaceProvider());
                androidx.camera.core.resolutionselector.ResolutionSelector resolution=new androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                    .setResolutionStrategy(new androidx.camera.core.resolutionselector.ResolutionStrategy(new android.util.Size(1600,1200),androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build();
                imageCapture = new ImageCapture.Builder().setResolutionSelector(resolution).setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                if(boundPreview!=null)provider.unbind(boundPreview);
                provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,cameraPreview,imageCapture);
                boundPreview=cameraPreview;binding=false;
                capture.setEnabled(!busy); show("Hold text steady. Say start reading to read aloud.");
                main.post(autoScan);
                if(getSharedPreferences("accessibility",MODE_PRIVATE).getBoolean("voiceEnabled",false)
                    && ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)voice.setActive(true);
            } catch (Exception error) { binding=false;imageCapture=null;show("Reading camera unavailable: "+error.getMessage()); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void captureText() {
        if (!active || destroyed || !autoReading || busy || imageCapture == null) return;
        busy = true; capture.setEnabled(!snapshotRequested);
        final boolean snapshot=snapshotRequested;
        final long scanStarted=SystemClock.elapsedRealtime();
        final long request = ++generation;
        show("Scanning text. Hold still.");
        Runnable deadline = () -> {
            if (active && request == generation && busy) {
                generation++; recognizer.cancel(); snapshotRequested=false;
                show("Reading took too long. Say open reading mode to retry.");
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
                if(snapshot) {
                    source=Source.SNAPSHOT; detectedText=""; text.setText("");
                    snapshotImage.setImageDrawable(null);
                    if(frozenImage!=null)frozenImage.recycle();
                    android.graphics.Matrix matrix=new android.graphics.Matrix();matrix.postRotate(rotation);
                    frozenImage=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),matrix,true);
                    if(frozenImage==bitmap)frozenImage=bitmap.copy(Bitmap.Config.ARGB_8888,false);
                    snapshotImage.setImageBitmap(frozenImage);snapshotImage.setVisibility(View.VISIBLE);
                    speech.speak("Snapshot captured.",AlertPriority.INFO,true);
                }
                show("Recognizing text"); recognizing = true;
                try {
                    recognizer.process(bitmap,rotation,preferences.language(), (recognized,error) -> {
                            bitmap.recycle(); recognizing = false;
                            if (active && !destroyed && autoReading && request == generation) {
                                if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Capture + OCR ms="+(SystemClock.elapsedRealtime()-scanStarted));
                                if(snapshot || !snapshotRequested) {
                                    if(snapshot)snapshotRequested=false;
                                    if (error==null) {
                                        detectedText=snapshot ? recognized : stability.accept(recognized);
                                        text.setText(detectedText.isEmpty() ? "Hold steady for readable text" : detectedText);
                                        show(source==Source.SNAPSHOT ? "Snapshot ready. Say start reading." : "Live text. Say start reading.");
                                        if(readWhenReady && !detectedText.isEmpty()) {
                                            readWhenReady=false; speech.readResumableDocument(detectedText);
                                        }
                                    } else show("Reading failed. Try clearer text.");
                                }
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
        if (active && request == generation) { snapshotRequested=false; show("Could not capture or read text. Try again."); }
        complete(deadline);
    }
    private void complete(Runnable deadline) {
        main.removeCallbacks(deadline); busy = false;
        if (destroyed) { if (recognizer != null) { recognizer.close(); recognizer = null; } }
        else capture.setEnabled(active && imageCapture != null && !snapshotRequested);
        if(active && autoReading && (source==Source.LIVE_VIDEO || snapshotRequested)) { main.removeCallbacks(autoScan); main.postDelayed(autoScan,snapshotRequested?0:300); }
    }
    private void show(String message) { if (!destroyed && status != null) status.setText(message); }
    @Override protected void onStop() {
        readWhenReady=false; snapshotRequested=false; stability.clear(); if(source==Source.LIVE_VIDEO)detectedText=""; active = false; binding=false; generation++; speech.pauseDocument();recognizer.cancel(); main.removeCallbacksAndMessages(null);
        if(voice!=null)voice.setActive(false);
        capture.setEnabled(false);
        if(provider!=null) { if(imageCapture!=null)provider.unbind(imageCapture);if(boundPreview!=null)provider.unbind(boundPreview); }
        imageCapture=null;boundPreview=null;
        super.onStop();
    }
    @Override protected void onDestroy() {
        destroyed = true; speech.close();
        if(frozenImage!=null){snapshotImage.setImageDrawable(null);frozenImage.recycle();frozenImage=null;}
        if(voice!=null)voice.close();
        // A pending recognition owns its bitmap until its task completes.
        if (!recognizing && recognizer != null) { recognizer.close(); recognizer = null; }
        super.onDestroy();
    }
}
