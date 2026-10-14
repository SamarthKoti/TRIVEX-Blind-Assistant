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
    private final java.util.concurrent.ExecutorService captureWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private ImageCapture imageCapture;
    private Preview boundPreview;
    private OfflineTextReader recognizer;
    private org.blindassist.app.vision.MotionMonitor motionMonitor;
    private OfflineVoiceActivator voice;
    private AppPreferences preferences;
    private boolean autoReading=true;
    private enum Source { LIVE_VIDEO, SNAPSHOT }
    private Source source=Source.LIVE_VIDEO;
    private boolean snapshotRequested, readWhenReady;
    private boolean guidanceEnabled=true;
    private String detectedText="";
    private final ReadingStability stability=new ReadingStability();
    private android.widget.ImageView snapshotImage;
    private Bitmap frozenImage;
    private final Runnable autoScan=new Runnable() {
        @Override public void run() {
            if(!active || destroyed || !autoReading || !captureRequested())return;
            if(!busy)captureText();
            else main.postDelayed(this,250);
        }
    };
    private SpeechOutput speech;
    private boolean active, destroyed, busy, recognizing;
    private boolean binding;
    private long generation,busyRequest;
    private long liveReadStarted;
    private String lastGuidance="";private long guidanceAt;
    private void guide(String message){
        show(message);
        // Display command hints, but do not recite executable phrases into the microphone.
        String spoken=message.equals("Document ready. Say start reading.")?"Text is ready for reading.":message.equals("Some lines are unclear. Take a snapshot.")?"Some lines are unclear.":message.equals("Snapshot has no readable text. Take another snapshot.")?"No readable text in the photo.":message;
        long now=SystemClock.elapsedRealtime();
        if(guidanceEnabled&&!speech.isReading()&&!speech.isSpeaking()&&(!message.equals(lastGuidance)||now-guidanceAt>15000)&&now-guidanceAt>4000){if(speech.speak(spoken,AlertPriority.INFO,false)){lastGuidance=message;guidanceAt=now;}}
    }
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
        motionMonitor=new org.blindassist.app.vision.MotionMonitor(this);
        recognizer = new OfflineTextReader(this);
        voice=new OfflineVoiceActivator(this,new OfflineVoiceActivator.Listener() {
            @Override public void onState(String message) { }
            @Override public void onProblem(String message) { show(message); }
            @Override public void onCommand(String command) {
                AssistantCommand parsed=AssistantCommand.parse(command);
                if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Reader command="+parsed.kind);
                if(speech.isSpeaking() && parsed.kind!=AssistantCommand.Kind.STOP_READING
                    && parsed.kind!=AssistantCommand.Kind.CANCEL && parsed.kind!=AssistantCommand.Kind.STOP_SPEAKING && parsed.kind!=AssistantCommand.Kind.GUIDE_STOP && parsed.kind!=AssistantCommand.Kind.PAUSE
                    && parsed.kind!=AssistantCommand.Kind.SPEED && parsed.kind!=AssistantCommand.Kind.SPEED_UP && parsed.kind!=AssistantCommand.Kind.SPEED_DOWN
                    && parsed.kind!=AssistantCommand.Kind.BACK_HOME && parsed.kind!=AssistantCommand.Kind.SNAPSHOT && parsed.kind!=AssistantCommand.Kind.START_READING)return;
                if(parsed.kind==AssistantCommand.Kind.STOP_READING_MODE)return;
                if(parsed.kind==AssistantCommand.Kind.SPEED||parsed.kind==AssistantCommand.Kind.SPEED_UP||parsed.kind==AssistantCommand.Kind.SPEED_DOWN){
                    float current=preferences.speed();float rate=parsed.kind==AssistantCommand.Kind.SPEED?Float.parseFloat(parsed.value):AssistantCommand.relativeRate(current,parsed.kind==AssistantCommand.Kind.SPEED_UP);
                    preferences.speed(rate);speech.applyReadingPreferences();speech.speak("Speech speed changed.",AlertPriority.INFO,true);return;
                }
                if(parsed.kind==AssistantCommand.Kind.BACK_HOME) {
                    backToHome();
                } else if(parsed.kind==AssistantCommand.Kind.STOP_READING || parsed.kind==AssistantCommand.Kind.CANCEL || parsed.kind==AssistantCommand.Kind.STOP_SPEAKING || parsed.kind==AssistantCommand.Kind.GUIDE_STOP) {
                    stopReading();
                } else if(parsed.kind==AssistantCommand.Kind.PAUSE) { backToHome(); } else if(parsed.kind==AssistantCommand.Kind.START_READING) {
                    startReading();
                } else if(parsed.kind==AssistantCommand.Kind.SNAPSHOT) {
                    takeSnapshot();
                } else if(parsed.kind==AssistantCommand.Kind.READING) {
                    returnToLive();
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
            @Override public void onSpoken(String value) {
                if(BuildConfig.DEBUG&&liveReadStarted!=0&&source==Source.LIVE_VIDEO&&speech.isReading()){
                    android.util.Log.d("TrivexReading","Live speech started elapsedMs="+(SystemClock.elapsedRealtime()-liveReadStarted));liveReadStarted=0;
                }
                if(voice!=null)voice.setOutputText(value);
            }
            @Override public void onActivity(boolean speaking) { if(voice!=null){voice.setPaused(false);voice.setOutputSpeaking(speaking);} }
        });
        if(state!=null)speech.restoreReading(state.getString("readingDocument",""),state.getInt("readingOffset",0));
        capture.setOnClickListener(v -> takeSnapshot());
        findViewById(R.id.readerStart).setOnClickListener(v -> startReading());
        findViewById(R.id.readerStop).setOnClickListener(v -> stopReading());
        findViewById(R.id.readerBack).setOnClickListener(v -> backToHome());
    }

    @Override protected void onStart() {
        super.onStart(); active = true;motionMonitor.start();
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
        if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Reader exit="+(command==null?"HOME_BUTTON_OR_COMMAND":AssistantCommand.parse(command).kind));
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
        readWhenReady=false;guidanceEnabled=false;
        main.removeCallbacks(autoScan);
        speech.pauseDocument();
        show("Reading paused. Say start reading to resume.");
    }
    private void startReading() {
        if(speech.isReading())return;
        if(BuildConfig.DEBUG&&source==Source.LIVE_VIDEO&&!snapshotRequested){liveReadStarted=SystemClock.elapsedRealtime();android.util.Log.d("TrivexReading","Live start requested ready="+!detectedText.isEmpty());}
        guidanceEnabled=true;
        if(snapshotRequested){readWhenReady=false;show("Recognizing text");return;}
        if(source==Source.SNAPSHOT&&!snapshotRequested&&detectedText.isEmpty()&&speech.readingText().isEmpty()){
            readWhenReady=false;guide("Snapshot has no readable text. Take another snapshot.");return;
        }
        if((detectedText.isEmpty() && speech.readingText().isEmpty()) || snapshotRequested) {
            readWhenReady=true;
            show("Waiting for readable text.");
            main.removeCallbacks(autoScan);main.post(autoScan);
        } else {
            readWhenReady=false;
            speech.readResumableDocument(detectedText);
        }
    }
    private boolean captureRequested(){return snapshotRequested||(source==Source.LIVE_VIDEO&&readWhenReady);}
    private void returnToLive(){
        stopReading();
        if(source==Source.SNAPSHOT||snapshotRequested){
            generation++;recognizer.cancel();snapshotRequested=false;source=Source.LIVE_VIDEO;
            speech.stop();detectedText="";text.setText("");stability.clear();
            snapshotImage.setImageDrawable(null);snapshotImage.setVisibility(View.GONE);
            if(frozenImage!=null){frozenImage.recycle();frozenImage=null;}
            capture.setEnabled(!busy&&imageCapture!=null);
        }
        bindCamera();show("Hold text steady. Say start reading to read aloud.");
    }
    private void takeSnapshot() {
        if(imageCapture==null || snapshotRequested)return;
        stopReading();speech.stop();
        guidanceEnabled=true;
        snapshotRequested=true;capture.setEnabled(false);
        main.removeCallbacks(autoScan);
        // Let the single in-flight capture finish; its live result is ignored.
        if(!busy)captureText();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("readingDocument",speech.readingText());state.putInt("readingOffset",speech.readingPosition());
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
        if (!active || destroyed || !autoReading || busy || imageCapture == null || !captureRequested()) return;
        // Motion alone does not make a frame unreadable. Let image quality and OCR
        // agreement decide; otherwise normal hand movement can starve live OCR.
        busy = true; capture.setEnabled(!snapshotRequested);
        final boolean snapshot=snapshotRequested;
        final long scanStarted=SystemClock.elapsedRealtime();
        final long request = ++generation;busyRequest=request;
        if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Capture started snapshot="+snapshot+" request="+request);
        show("Scanning text. Hold still.");
        Runnable deadline = () -> {
            if (active && request == generation && busy) {
                generation++; recognizer.cancel(); snapshotRequested=false;readWhenReady=false;
                guide("Reading took too long. Hold steady and try again.");
                recognizer.whenIdle(()->complete(null,request));
            }
        };
        main.postDelayed(deadline,15000);
        imageCapture.takePicture(ContextCompat.getMainExecutor(this), new ImageCapture.OnImageCapturedCallback() {
            @Override public void onCaptureSuccess(@NonNull ImageProxy image) {
                if (!active || destroyed || request != generation) {
                    image.close(); complete(deadline,request); return;
                }
                int rotation = image.getImageInfo().getRotationDegrees();
                final long capturedAt=SystemClock.elapsedRealtime();
                captureWorker.execute(()->{
                    Bitmap converted;
                    try{converted=image.toBitmap();}catch(Exception error){image.close();main.post(()->fail(request,deadline));return;}
                    image.close();
                    if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Capture stages snapshot="+snapshot+" captureMs="+(capturedAt-scanStarted)+" conversionMs="+(SystemClock.elapsedRealtime()-capturedAt)+" size="+converted.getWidth()+"x"+converted.getHeight()+" rotation="+rotation);
                    main.post(()->{
                        if(!active||destroyed||request!=generation){converted.recycle();complete(deadline,request);return;}
                        processCaptured(converted,rotation,snapshot,request,deadline,scanStarted);
                    });
                });
            }
            @Override public void onError(@NonNull ImageCaptureException error) { fail(request,deadline); }
        });
    }
    private void processCaptured(Bitmap bitmap,int rotation,boolean snapshot,long request,Runnable deadline,long scanStarted){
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
                    recognizer.process(bitmap,rotation,preferences.language(),snapshot, (recognized,error) -> {
                            bitmap.recycle(); recognizing = false;
                            if (active && !destroyed && autoReading && request == generation) {
                                if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Capture + OCR ms="+(SystemClock.elapsedRealtime()-scanStarted));
                                if(snapshot || !snapshotRequested) {
                                    if(snapshot)snapshotRequested=false;
                                    if(snapshot){
                                        readWhenReady=false;
                                        if(error!=null||recognized.trim().isEmpty()){
                                            detectedText="";speech.stop();text.setText("");
                                            guide(error==null?"Snapshot has no readable text. Take another snapshot.":"Reading failed. Try clearer text.");
                                        }else{
                                            detectedText=recognized;speech.restoreReading(detectedText,0);text.setText(detectedText);
                                            if(recognizer.boundary()!=ReadingContent.Boundary.COMPLETE_ENOUGH)
                                                speech.queueStatus("Part of the text may be outside the image.");
                                            show("Snapshot ready. Say start reading.");
                                            speech.queueStatus("Snapshot ready. Say start reading.");
                                        }
                                        complete(deadline,request);return;
                                    }
                                    acceptLiveText(recognized,error);
                                }
                            }
                            complete(deadline,request);
                        });
                } catch (Exception error) {
                    bitmap.recycle(); recognizing = false; fail(request,deadline);
                }
    }

    private void acceptLiveText(String recognized,Exception error){
        // Only the pending explicit Start owns this result. Stop, Snapshot and
        // lifecycle cancellation cannot accidentally start or replace a document.
        if(source!=Source.LIVE_VIDEO||snapshotRequested||!readWhenReady)return;
        readWhenReady=false;
        if(error!=null||recognized==null||recognized.trim().isEmpty()){
            guide(error instanceof OfflineTextReader.QualityException?error.getMessage():"Text is not clear. Adjust the phone and try again.");return;
        }
        // OfflineTextReader already checked image usability and ordered OCR lines.
        // One requested capture is not continuous multi-frame scene verification.
        detectedText=recognized.trim();speech.restoreReading(detectedText,0);text.setText(detectedText);
        show(recognizer.boundary()==ReadingContent.Boundary.COMPLETE_ENOUGH?"Document ready. Say start reading.":ReadingContent.guidance(recognizer.boundary()));
        if(BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Live text accepted chars="+detectedText.length()+" elapsedMs="+(liveReadStarted==0?0:SystemClock.elapsedRealtime()-liveReadStarted));
        speech.readResumableDocument(detectedText);
    }
    private void fail(long request, Runnable deadline) {
        if (active && request == generation) { snapshotRequested=false;readWhenReady=false; guide("Could not capture or read text. Try again."); }
        complete(deadline,request);
    }
    private void complete(Runnable deadline,long request) {
        if(deadline!=null)main.removeCallbacks(deadline);if(request!=busyRequest)return; busy = false;
        if (destroyed) { if (recognizer != null) { recognizer.close(); recognizer = null; } }
        else capture.setEnabled(active && imageCapture != null && !snapshotRequested);
        if(active && autoReading && captureRequested()) { main.removeCallbacks(autoScan);main.post(autoScan); }
    }
    private void show(String message) { if (!destroyed && status != null) status.setText(SpokenText.localize(preferences==null?"en":preferences.language(),message)); }
    @Override protected void onStop() {
        motionMonitor.close();
        readWhenReady=false; snapshotRequested=false; stability.clear(); if(source==Source.LIVE_VIDEO)detectedText=""; active = false; binding=false; generation++; speech.pauseDocument();recognizer.cancel(); main.removeCallbacksAndMessages(null);
        if(voice!=null)voice.setActive(false);
        capture.setEnabled(false);
        if(provider!=null) { if(imageCapture!=null)provider.unbind(imageCapture);if(boundPreview!=null)provider.unbind(boundPreview); }
        imageCapture=null;boundPreview=null;
        super.onStop();
    }
    @Override protected void onDestroy() {
        destroyed = true; captureWorker.shutdown();speech.close();
        if(frozenImage!=null){snapshotImage.setImageDrawable(null);frozenImage.recycle();frozenImage=null;}
        if(voice!=null)voice.close();
        // A pending recognition owns its bitmap until its task completes.
        if (!recognizing && recognizer != null) { recognizer.close(); recognizer = null; }
        super.onDestroy();
    }
}
