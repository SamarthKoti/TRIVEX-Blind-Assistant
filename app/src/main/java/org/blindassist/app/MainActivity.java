package org.blindassist.app;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.util.Size;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.*;
import androidx.camera.core.resolutionselector.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.*;
import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;
import org.blindassist.app.audio.SpeechOutput;
import org.blindassist.app.audio.OfflineVoiceActivator;
import org.blindassist.app.vision.*;
import org.blindassist.core.*;
import java.util.*;
import java.util.concurrent.*;

/** Java Activity connects the XML screen, camera, pure-Java awareness engine and offline speech. */
public final class MainActivity extends AppCompatActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AwarenessEngine awareness = new AwarenessEngine();
    private PreviewView preview;
    private TextView statusView, problemView, placeholder;
    private MaterialButton startButton, muteButton, permissionButton, retryButton;
    private SharedPreferences preferences;
    private AppPreferences options;
    private SosController sos;
    private LocationPanel locationFeature;
    private View settingsPanel, sosPanel;
    private android.app.Dialog settingsDialog, sosDialog, guideDialog;
    private final SceneNarrator narrator=new SceneNarrator();
    private Spinner languagePicker, speedPicker;
    private EditText contactInput;
    private TextView sosStatus;
    private List<TrackedObject> currentObjects = new ArrayList<>();
    private String returnedCommand;
    private final ActivityResultLauncher<Intent> readingLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if(result.getResultCode()==RESULT_OK && result.getData()!=null) {
            returnedCommand=result.getData().getStringExtra("command");
            if(this.resumed) { String command=returnedCommand;returnedCommand=null;handleCommand(command); }
        }
    });
    private YoloDetector detector;
    private GeminiCamera gemini;
    private long lastGeminiSpeech;
    private String lastGeminiText="";
    private String geminiStatus="Gemini connecting";
    private ProcessCameraProvider cameraProvider;
    private ImageAnalysis analysis;
    private Preview boundPreview;
    private SpeechOutput speech;
    private OfflineVoiceActivator voice;
    private MaterialButton voiceButton;
    private TextView voiceStatus;
    private GestureDetector gestures;
    private AccessibilityManager accessibility;
    private boolean resumed, voiceEnabled, voiceFailed, pendingStart, gestureAllowed, consumeDoubleTap;
    private boolean cameraPermissionInFlight, startupPermissionsInFlight;
    private final ActivityResultLauncher<String[]> startupPermissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            startupPermissionsInFlight=false;
            finishStartupPermissions();
        });
    private long lastCameraTap = -1000;
    private final Runnable resumeVoice = () -> reconcileVoice();
    private boolean running, starting, loading, muted, showDetails;
    private volatile boolean destroyed;
    private volatile long generation;
    private long startedAt, lastResult, fpsWindow;
    private int frameCount;
    private float fps;
    private long inferenceMs, processingMs;
    private String status = "Loading offline detector";
    private String voiceError;
    private String modelError, cameraError, speechError, objects = "No current observations";
    private String lastSpoken = "No announcements yet";

    private final ActivityResultLauncher<String> permissionLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            cameraPermissionInFlight=false;
            status = granted ? "Ready when you are" : "Camera permission needed";
            if (!granted) pendingStart = false;
            if (granted && pendingStart && resumed) requestCameraStart();
            render();
        });
    private final ActivityResultLauncher<String> microphoneLauncher =
        registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            voiceEnabled = granted; voiceFailed = false;
            preferences.edit().putBoolean("voiceEnabled",granted).apply();
            if (!granted) voiceStatus.setText("Microphone access denied. Double tap the background or use Open camera.");
            reconcileVoice(); render();
        });

    private final Runnable watchdog = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            if (running) {
                long now = SystemClock.elapsedRealtime();
                long age = now - (lastResult == 0 ? startedAt : lastResult);
                if (lastResult > 0 && age > 1000) {
                    objects = "Waiting for a fresh observation"; render();
                }
                if (age > (lastResult == 0 ? 8000 : 3000)) {
                    stopCamera();
                    cameraError = "No recent camera results. Keep the app visible and tap Start to retry.";
                    status = "Detection stopped"; render();
                    speech.speak("Detection stopped. No recent camera results.", AlertPriority.INFO, true);
                }
            }
            main.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        motionMonitor=new org.blindassist.app.vision.MotionMonitor(this);
        gemini=new GeminiCamera(BuildConfig.GEMINI_API_KEY,(text,capturedAt,token) -> main.post(() -> {
            long now=SystemClock.elapsedRealtime();
            if(cameraContextActive() && !muted && token==gemini.session()
                && now-lastLocalGuidance>8000
                && CameraContextSpeech.eligible(text,capturedAt,now,lastGeminiText,lastGeminiSpeech)
                && !speech.isSpeaking() && speech.speak(now-capturedAt>8000 ? earlierViewPrefix()+text : text,AlertPriority.INFO,false)) {
                lastGeminiSpeech=now; lastGeminiText=text; narrator.accept(now);
                GeminiCamera.diagnostic("Gemini response accepted by TTS");
            } else GeminiCamera.diagnostic("Gemini speech suppressed: active="+cameraContextActive()+", muted="+muted+", busy="+(speech!=null && speech.isSpeaking())+", ageMs="+(now-capturedAt));
        }));
        gemini.setStatusListener((message,token) -> main.post(() -> {
            if(cameraContextActive() && token==gemini.session()) { geminiStatus=message; render(); }
        }));
        startupPermissionsInFlight=state!=null && state.getBoolean("startupPermissionsInFlight",false);
        setContentView(R.layout.activity_main);
        View root = findViewById(R.id.root);
        root.setBackground(new org.blindassist.app.ui.AuroraDrawable());
        findViewById(R.id.cameraActivationArea).setBackground(new org.blindassist.app.ui.GlassDrawable(getResources().getDisplayMetrics().density,28,false));
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        findViewById(R.id.cameraActivationArea).setClipToOutline(true);
        findViewById(R.id.cameraActivationArea).setElevation(3*getResources().getDisplayMetrics().density);
        preview = findViewById(R.id.cameraPreview);
        preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);
        statusView = findViewById(R.id.status); problemView = findViewById(R.id.problem);
        placeholder = findViewById(R.id.cameraPlaceholder);
        startButton = findViewById(R.id.startButton); muteButton = findViewById(R.id.muteButton);
        permissionButton = findViewById(R.id.permissionButton); retryButton = findViewById(R.id.retryButton);
        accessibility = (AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        for (int heading : new int[]{R.id.brandHeading})
            ViewCompat.setAccessibilityHeading(findViewById(heading),true);
        gestures = new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }
            @Override public boolean onDoubleTap(MotionEvent event) {
                startButton.performClick();
                return true;
            }
        });
        startButton.setOnTouchListener((view,event) -> {
            if(accessibility!=null && accessibility.isTouchExplorationEnabled())return false;
            gestures.onTouchEvent(event);return true;
        });
        preferences = getSharedPreferences("accessibility",MODE_PRIVATE);
        muted = preferences.getBoolean("muted", false);
        voiceEnabled = preferences.getBoolean("voiceEnabled",false);
        options = new AppPreferences(this);
        createSpeech();
        setupSettings();
        findViewById(R.id.guideButton).setOnClickListener(v -> openGuide());
        locationFeature=new LocationPanel(this,options,message -> { speech.stop();speech.speak(message,AlertPriority.INFO,true); });
        findViewById(R.id.locationButton).setOnClickListener(v -> openLocation(false));
        voice = new OfflineVoiceActivator(this,new OfflineVoiceActivator.Listener() {
            @Override public void onState(String message) { if (!destroyed) voiceStatus.setText(message); }
            @Override public void onCommand(String command) { if (resumed && voiceEnabled) handleCommand(command); }
            @Override public void onFeedback(String message) { if(resumed && voiceEnabled){voiceStatus.setText(message);speech.speak(message,AlertPriority.INFO,true);} }
            @Override public void onProblem(String message) {
                if (!destroyed) { voiceFailed = true; voiceError=message;voiceStatus.setText(message);render();if(speech!=null)speech.speak(message,AlertPriority.INFO,true); }
            }
        });
        voice.setRealtimeControls(true);
        voiceButton.setOnClickListener(v -> {
            if(startupPermissionsInFlight)return;
            if (voiceEnabled && !voiceFailed) {
                voiceEnabled = false;
                preferences.edit().putBoolean("voiceEnabled",false).apply();
                reconcileVoice(); render();
            } else {
                voiceFailed = false;voiceError=null;
                if (ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                    microphoneLauncher.launch(Manifest.permission.RECORD_AUDIO);
                else {
                    voiceEnabled = true;
                    preferences.edit().putBoolean("voiceEnabled",true).apply();
                    reconcileVoice(); render();
                }
            }
        });
        startButton.setOnClickListener(v -> {
            long now = SystemClock.elapsedRealtime();
            if (now - lastCameraTap < 700) return;
            lastCameraTap = now;
            if (running || starting) {
                stopCamera();
                speech.speak("Detection paused.", AlertPriority.INFO, true);
                main.postDelayed(resumeVoice,1200);
            } else requestCameraStart();
        });
        permissionButton.setOnClickListener(v -> {
            if (permissionPermanentlyDenied()) openAppSettings();
            else { pendingStart=true; requestCameraStart(); }
        });
        muteButton.setOnClickListener(v -> {
            muted = !muted;
            preferences.edit().putBoolean("muted",muted).apply();
            if (muted) speech.stop();
            else narrator.reset();
            render();
        });
        retryButton.setOnClickListener(v -> {
            if (detector == null) loadModel();
            else if (speechError != null) openSpeechSettings();
            else { cameraError = null; render(); }
        });
        loadModel();
    }


    private void setupSettings() {
        settingsPanel=getLayoutInflater().inflate(R.layout.panel_settings,new FrameLayout(this),false);
        sosPanel=getLayoutInflater().inflate(R.layout.panel_sos,new FrameLayout(this),false);
        settingsPanel.setBackground(new org.blindassist.app.ui.AuroraDrawable());
        sosPanel.setBackground(new org.blindassist.app.ui.AuroraDrawable());
        settingsPanel.findViewById(R.id.settingsPanel).setBackground(null);
        sosPanel.findViewById(R.id.sosPanel).setBackground(null);
        settingsDialog=makeDialog(settingsPanel);sosDialog=makeDialog(sosPanel);
        voiceButton=settingsPanel.findViewById(R.id.voiceButton);
        voiceStatus=settingsPanel.findViewById(R.id.voiceStatus);
        languagePicker=settingsPanel.findViewById(R.id.languagePicker);speedPicker=settingsPanel.findViewById(R.id.speedPicker);
        contactInput=sosPanel.findViewById(R.id.contactInput);sosStatus=sosPanel.findViewById(R.id.sosStatus);
        settingsPanel.findViewById(R.id.settingsClose).setOnClickListener(v -> settingsDialog.dismiss());
        sosPanel.findViewById(R.id.sosClose).setOnClickListener(v -> sosDialog.dismiss());
        contactInput.setText(options.contact());
        languagePicker.setAdapter(new org.blindassist.app.ui.BlueSpinnerAdapter(languagePicker,AppPreferences.NAMES));
        speedPicker.setAdapter(new org.blindassist.app.ui.BlueSpinnerAdapter(speedPicker,new String[]{"0.75x","1x","1.25x","1.5x","2x"}));
        languagePicker.setSelection(Arrays.asList(AppPreferences.CODES).indexOf(options.language()));
        for(int i=0;i<AppPreferences.RATES.length;i++)if(AppPreferences.RATES[i]==options.speed())speedPicker.setSelection(i);
        languagePicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id) {
                if(!options.language().equals(AppPreferences.CODES[position])) { options.language(AppPreferences.CODES[position]);speech.applyPreferences();narrator.reset();voiceFailed=false;voiceError=null;guideDialog=null;reconcileVoice(); }
            }
        });
        speedPicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent,View view,int position,long id) {
                if(options.speed()!=AppPreferences.RATES[position]) { options.speed(AppPreferences.RATES[position]);speech.applyPreferences();narrator.reset(); }
            }
        });
        sos=new SosController(this,options,message -> { sosStatus.setText(message); speech.queueStatus(message); });
        findViewById(R.id.settingsButton).setOnClickListener(v -> showPanel(settingsDialog));
        findViewById(R.id.sosButton).setOnClickListener(v -> showPanel(sosDialog));
        sosPanel.findViewById(R.id.saveContact).setOnClickListener(v -> saveContact(contactInput.getText().toString()));
        sosPanel.findViewById(R.id.sosCall).setOnClickListener(v -> requestSos(false));
        sosPanel.findViewById(R.id.sosLocation).setOnClickListener(v -> requestSos(true));
        sosPanel.findViewById(R.id.sosCancel).setOnClickListener(v -> requestEmergency());
    }
    private android.app.Dialog makeDialog(View content) {
        android.app.Dialog dialog=new android.app.Dialog(this);dialog.setContentView(content);
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        return dialog;
    }
    private void showPanel(android.app.Dialog dialog) {
        if(gemini!=null)gemini.stop();
        if(guideDialog!=null && dialog!=guideDialog)guideDialog.dismiss();
        if(dialog!=settingsDialog)settingsDialog.dismiss();if(dialog!=sosDialog)sosDialog.dismiss();
        if(locationFeature!=null)locationFeature.dismiss();
        dialog.show();
        if(dialog.getWindow()!=null) { dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);dialog.getWindow().setGravity(Gravity.BOTTOM); }
    }
    private void dismissPanels() { if(guideDialog!=null)guideDialog.dismiss(); settingsDialog.dismiss();sosDialog.dismiss();if(locationFeature!=null)locationFeature.dismiss(); }
    private void openGuide() { openGuide(null); }
    private void openGuide(String selectedLanguage) { openGuide(selectedLanguage,false); }
    private void openGuide(String selectedLanguage,boolean features) {
        if(guideDialog!=null)guideDialog.dismiss();
        View content=getLayoutInflater().inflate(R.layout.panel_guide,new FrameLayout(this),false);
        content.setBackground(new org.blindassist.app.ui.AuroraDrawable());
        LinearLayout entries=content.findViewById(R.id.guideEntries);
        String[] codes={"en","hi","kn","mr","te"};
        String[] names={"English","Hindi","Kannada","Marathi","Telugu"};
        java.util.List<LinearLayout> sections=new java.util.ArrayList<>();
        org.blindassist.app.ui.GlassButton featureButton=new org.blindassist.app.ui.GlassButton(this,null);
        featureButton.setText("TRIVEX features");entries.addView(featureButton,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout featureSection=new LinearLayout(this);featureSection.setOrientation(LinearLayout.VERTICAL);
        for(CommandGuide.Entry entry:org.blindassist.core.FeatureGuide.entries(options.language())) {
            TextView title=new TextView(this);title.setText(entry.command);title.setTextSize(18);title.setTextColor(0xFFF7FBFF);title.setTypeface(null,android.graphics.Typeface.BOLD);
            title.setPadding(0,(int)(16*getResources().getDisplayMetrics().density),0,0);featureSection.addView(title);
            TextView explanation=new TextView(this);explanation.setText(entry.purpose);explanation.setTextSize(16);explanation.setTextColor(0xFFE3EEFF);featureSection.addView(explanation);
        }
        featureSection.setVisibility(features?View.VISIBLE:View.GONE);entries.addView(featureSection);sections.add(featureSection);
        featureButton.setOnClickListener(v -> { speech.stop();for(LinearLayout other:sections)other.setVisibility(other==featureSection?View.VISIBLE:View.GONE); });
        for(int i=0;i<codes.length;i++) {
            String language=codes[i];
            org.blindassist.app.ui.GlassButton button=new org.blindassist.app.ui.GlassButton(this,null);
            button.setText(names[i]);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
            params.topMargin=(int)(12*getResources().getDisplayMetrics().density);entries.addView(button,params);
            LinearLayout section=new LinearLayout(this);section.setOrientation(LinearLayout.VERTICAL);
            for(CommandGuide.Entry entry:CommandGuide.entries(language)) {
                TextView command=new TextView(this);command.setText(entry.command);command.setTextSize(18);command.setTextColor(0xFFF7FBFF);
                command.setTypeface(null,android.graphics.Typeface.BOLD);
                command.setPadding(0,(int)(16*getResources().getDisplayMetrics().density),0,0);section.addView(command);
                TextView purpose=new TextView(this);purpose.setText(entry.purpose);purpose.setTextSize(16);purpose.setTextColor(0xFFE3EEFF);section.addView(purpose);
            }
            section.setVisibility(language.equals(selectedLanguage)?View.VISIBLE:View.GONE);
            entries.addView(section);sections.add(section);
            button.setOnClickListener(v -> { speech.stop();for(LinearLayout other:sections)other.setVisibility(other==section?View.VISIBLE:View.GONE); });
            if(language.equals(selectedLanguage))content.post(() -> ((android.widget.ScrollView)content).smoothScrollTo(0,button.getTop()));
        }
        guideDialog=makeDialog(content);
        guideDialog.setOnDismissListener(dialog -> {
            // A previous guide can finish dismissing after the replacement is already visible.
            if(dialog==guideDialog)voice.setGuideControls(false);
        });
        content.findViewById(R.id.guideClose).setOnClickListener(v -> handleCommand("back to home"));
        showPanel(guideDialog);
        voice.setGuideControls(true);
    }
    private void prepareLocation() { if(guideDialog!=null)guideDialog.dismiss();settingsDialog.dismiss();sosDialog.dismiss();stopCamera(); }
    private void openLocation(boolean saveHome) { if(startupPermissionsInFlight)return;prepareLocation();locationFeature.open(saveHome); }
    private void openReading() {
        dismissPanels(); stopCamera();
        // Release the microphone before another Activity acquires it.
        voice.setActive(false);
        voice.whenStopped(() -> { if(resumed && !destroyed)readingLauncher.launch(new Intent(this,TextReaderActivity.class)); });
    }
    private void requestEmergency() { if(startupPermissionsInFlight)return;stopCamera();sos.requestEmergency();reconcileVoice(); }
    private void requestSos(boolean location) { if(startupPermissionsInFlight)return;stopCamera();sos.request(location);reconcileVoice(); }
    private void saveContact(String number) {
        String message=options.contact(number)?"Emergency contact saved.":"Enter a valid phone number.";
        sosStatus.setText(message);speech.speak(message,AlertPriority.INFO,true);
    }
    private void handleCommand(String raw) {
        AssistantCommand command=AssistantCommand.parse(raw);
        switch(command.kind) {
            case BACK_HOME: dismissPanels();stopCamera();speech.stop();break;
            case FEATURES: openGuide(null,true);speech.readDocument(org.blindassist.core.FeatureGuide.spoken(options.language()));break;
            case GUIDE: openGuide(options.language());speech.readDocument(CommandGuide.spoken(options.language()));break;
            case GUIDE_STOP: if(guideDialog!=null && guideDialog.isShowing())speech.stop();break;
            case CAMERA: dismissPanels();requestCameraStart();break;
            case PAUSE: stopCamera();break;
            case READING: openReading();break;
            case SETTINGS: showPanel(settingsDialog);break;
            case SOS: showPanel(sosDialog);break;
            case OPEN_LOCATION: prepareLocation();locationFeature.openScreen();break;
            case SHOW_LOCATION: openLocation(false);break;
            case HOME_ADDRESS: prepareLocation();locationFeature.readHome();break;
            case SET_HOME_LOCATION: openLocation(true);break;
            case EMERGENCY: showPanel(sosDialog);requestEmergency();break;
            case CALL: showPanel(sosDialog);requestSos(false);break;
            case LOCATION: showPanel(sosDialog);requestSos(true);break;
            case CANCEL: stopService(new Intent(this,EmergencyLocationService.class));sos.cancel();speech.stop();break;
            case MUTE: if(!muted)muteButton.performClick();break;
            case UNMUTE: if(muted)muteButton.performClick();break;
            case LANGUAGE: options.language(command.value); speech.applyPreferences(); narrator.reset(); voiceFailed=false;voiceError=null;guideDialog=null;languagePicker.setSelection(Arrays.asList(AppPreferences.CODES).indexOf(command.value));reconcileVoice();break;
            case SPEED: options.speed(Float.parseFloat(command.value)); speech.applyPreferences(); narrator.reset(); for(int i=0;i<AppPreferences.RATES.length;i++)if(AppPreferences.RATES[i]==options.speed())speedPicker.setSelection(i);break;
            case SPEED_UP: case SPEED_DOWN:
                handleCommand("fix to "+AssistantCommand.relativeRate(options.speed(),command.kind==AssistantCommand.Kind.SPEED_UP));
                speech.speak("Voice speed "+options.speed()+" times.",AlertPriority.INFO,true);break;
            case CONTACT: contactInput.setText(command.value);saveContact(command.value);break;
            case SAVE_CONTACT: if(sosDialog.isShowing())saveContact(contactInput.getText().toString());break;
            case ADD_PHONE_NUMBER: case CHANGE_PHONE_NUMBER:
                if(sosDialog.isShowing()) {
                    sosStatus.setText("Tell me the phone number including country code.");
                    speech.speak("Tell me the phone number including country code.",AlertPriority.INFO,true);
                }
                break;
            case EDIT_CONTACT:
                if(sosDialog.isShowing()) {
                    if(command.value.isEmpty()) { sosStatus.setText("Enter a valid phone number.");speech.speak("Enter a valid phone number.",AlertPriority.INFO,true); }
                    else {
                        contactInput.setText(command.value);contactInput.setSelection(command.value.length());
                        sosStatus.setText("Phone number entered. Say save contact to save it.");
                        speech.speak("Phone number entered. Say save contact to save it.",AlertPriority.INFO,true);
                    }
                }
                break;
            case DETAILS: break;
            case HIDE_DETAILS: break;
            case DESCRIBE: describe();break;
            case VOICE_OFF: if(voiceEnabled)voiceButton.performClick();break;
            default: break;
        }
    }

    private boolean cameraGranted() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }
    private boolean permissionPermanentlyDenied() {
        return preferences.getBoolean("cameraAsked",false) && !cameraGranted()
            && !shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
    }
    private void createSpeech() {
        if (speech != null) speech.close();
        speech = new SpeechOutput(this, new SpeechOutput.Listener() {
            @Override public void onProblem(String problem) {
                if (!destroyed) { speechError = problem; render(); }
            }
            @Override public void onActivity(boolean speaking) { if(voice!=null)voice.setOutputSpeaking(speaking); }
            @Override public void onSpoken(String text) {
                if(voice!=null)voice.setOutputText(text);
                if(running && !lastGeminiText.isEmpty() && text.endsWith(lastGeminiText))GeminiCamera.diagnostic("Gemini TTS playback started");
                if (!destroyed) { lastSpoken = text; render(); }
            }
        });
    }

    private void loadModel() {
        if (loading || detector != null || destroyed) return;
        loading = true; modelError = null; status = "Loading offline detector"; render();
        executor.execute(() -> {
            try {
                YoloDetector loaded = new YoloDetector(getApplicationContext());
                main.post(() -> {
                    loading = false;
                    if (destroyed) closeDetector(loaded);
                    else {
                        detector = loaded; status = "Ready when you are"; render();
                        if (pendingStart && resumed) requestCameraStart();
                        reconcileVoice();
                    }
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (!destroyed) {
                        loading = false; modelError = readable(error); status = "Detector unavailable"; render();
                    }
                });
            }
        });
    }

    private void startCamera() {
        if (detector == null || !cameraGranted() || running || starting || destroyed || !resumed) return;
        pendingStart = false;
        motionMonitor.start();
        starting = true; status = "Starting camera"; cameraError = null;
        reconcileVoice();
        awareness.reset(); narrator.reset();
        final long session = ++generation;
        final YoloDetector currentDetector = detector;
        render();
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (destroyed || session != generation) return;
            try {
                cameraProvider = future.get();
                int rotation = preview.getDisplay() == null ? Surface.ROTATION_0 : preview.getDisplay().getRotation();
                ResolutionSelector resolution = new ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(new ResolutionStrategy(new Size(1280,960),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build();
                Preview cameraPreview = new Preview.Builder().setTargetRotation(rotation)
                    .setResolutionSelector(resolution).build();
                cameraPreview.setSurfaceProvider(preview.getSurfaceProvider());
                ImageAnalysis pipeline = new ImageAnalysis.Builder().setTargetRotation(rotation)
                    .setResolutionSelector(resolution)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                pipeline.setAnalyzer(executor, new CameraAnalyzer(currentDetector, new CameraAnalyzer.Listener() {
                    @Override public void onQuality(FrameQuality quality,long capturedAt) { main.post(()->{if(session==generation){sceneQuality=quality;qualityAt=capturedAt;}}); }
                    @Override public void onFrame(android.graphics.Bitmap frame, long capturedAt) {
                        if(session==generation && SystemClock.elapsedRealtime()-capturedAt<=1000)gemini.offer(frame);
                    }
                    @Override public void onResult(List<Detection> detections, long timeMs, long admittedAt) {
                        main.post(() -> {
                            if (!destroyed && session == generation && running) accept(detections,timeMs,admittedAt);
                        });
                    }
                    @Override public void onError(Exception error) {
                        main.post(() -> {
                            if (!destroyed && session == generation) {
                                stopCamera(); cameraError = readable(error); status = "Detection stopped"; render();
                                speech.speak("Detection stopped. Check the app.",AlertPriority.INFO,true);
                            }
                        });
                    }
                }));
                cameraProvider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,cameraPreview,pipeline);
                analysis = pipeline; boundPreview=cameraPreview;
                starting = false; running = true; startedAt = SystemClock.elapsedRealtime();
                gemini.enable(cameraContextActive() && !muted,options.language(),objects);
                lastResult = 0; fpsWindow = startedAt; frameCount = 0;
                status = "Observing your surroundings"; lastSpoken = "Waiting for an observation";
                preview.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                render();
                speech.speak("Detection started.",AlertPriority.INFO,true);
            } catch (Exception error) {
                stopCamera(); cameraError = readable(error); status = "Camera unavailable"; render();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private String earlierViewPrefix() {
        switch(options.language()) {
            case "hi": return "कुछ क्षण पहले का दृश्य: ";
            case "kn": return "ಕೆಲವು ಕ್ಷಣಗಳ ಹಿಂದಿನ ದೃಶ್ಯ: ";
            case "mr": return "काही क्षणांपूर्वीचे दृश्य: ";
            case "te": return "కొన్ని క్షణాల క్రితం దృశ్యం: ";
            default: return "Earlier camera view: ";
        }
    }
    private boolean cameraContextActive() {
        return running && resumed && !destroyed && speech!=null && !speech.isReading()
            && (settingsDialog==null || !settingsDialog.isShowing())
            && (sosDialog==null || !sosDialog.isShowing())
            && (guideDialog==null || !guideDialog.isShowing());
    }
    private void accept(List<Detection> detections, long timeMs, long admittedAt) {
        gemini.enable(cameraContextActive() && !muted,options.language(),objects);
        long now = SystemClock.elapsedRealtime();
        processingMs = now - admittedAt; inferenceMs = timeMs;
        if (processingMs < 0 || processingMs > 1000) {
            currentObjects.clear(); awareness.reset(); perception.reset(); sceneQuality=null; objects = "Waiting for a fresh observation";
            String warning=navigation.evaluate(null,now,cameraContextActive());
            if(!muted&&!warning.isEmpty()&&speech.speak(warning,AlertPriority.CAUTION,false))lastLocalGuidance=now;
            status = "Processing is too slow for current observations"; render(); return;
        }
        lastResult = now;
        frameCount++;
        if (now - fpsWindow >= 1000) {
            fps = frameCount * 1000f / (now - fpsWindow); frameCount = 0; fpsWindow = now;
        }
        AwarenessFrame frame = awareness.update(detections,now);
        List<TrackedObject> ordered = new ArrayList<>(frame.objects);
        currentObjects = ordered;
        ordered.sort(Comparator.comparingDouble(o -> -o.detection.box.area()));
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < Math.min(5,ordered.size()); i++) {
            TrackedObject o = ordered.get(i);
            if (i > 0) text.append('\n');
            text.append(LanguageText.object(options.language(),o.detection.label,o.direction));
        }
        objects = text.length() == 0 ? "No current observations" : text.toString();
        status = "Observing your surroundings";
        render();
        SceneState scene=perception.update(frame.objects,qualityAt==admittedAt&&!motionMonitor.moving()?sceneQuality:null,admittedAt,now);
        if(cameraContextActive()&&!muted){
            String guidance=navigation.evaluate(scene,now,true);
            if(!guidance.isEmpty()&&speech.speak(guidance,AlertPriority.CAUTION,false))lastLocalGuidance=now;
            else if(now-lastLocalGuidance>8000&&now-lastGeminiSpeech>10000&&frame.announcement!=null)
                { for(TrackedObject object:frame.objects)if(object.id==frame.announcement.trackId){speech.speak(LanguageText.object(options.language(),object.detection.label,object.direction),AlertPriority.INFO,false);break;} }
        }
    }
    private final ScenePerceptionEngine perception=new ScenePerceptionEngine();
    private final NavigationGuidance navigation=new NavigationGuidance();
    private FrameQuality sceneQuality;
    private org.blindassist.app.vision.MotionMonitor motionMonitor;
    private long qualityAt,lastLocalGuidance;
    private void describe() {
        if(running)gemini.requestDescription();
        else { dismissPanels(); requestCameraStart(); }
    }
    private void stopCamera() {
        if(motionMonitor!=null)motionMonitor.close();
        if(gemini!=null)gemini.stop();
        lastGeminiSpeech=0; lastGeminiText="";
        generation++; starting = false; running = false; pendingStart = false;
        perception.reset();navigation.reset();sceneQuality=null;qualityAt=0;lastLocalGuidance=0;
        if (analysis != null) { analysis.clearAnalyzer(); if(cameraProvider!=null)cameraProvider.unbind(analysis); analysis = null; }
        if(cameraProvider!=null && boundPreview!=null)cameraProvider.unbind(boundPreview);
        boundPreview=null;
        currentObjects.clear(); narrator.reset(); awareness.reset(); lastResult = 0; fps = 0; inferenceMs = 0; processingMs = 0;
        if (speech != null) speech.stop();
        objects = "No current observations"; lastSpoken = "Detection paused"; status = "Detection paused";
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        render();
    }

    private void render() {
        if (statusView == null || destroyed) return;
        setText(statusView,running ? "Camera on · Double tap to pause" : loading ? "Preparing camera…" : !voiceEnabled ? "Enable voice in Settings" : "");
        String problem = modelError != null ? modelError : cameraError != null ? cameraError : speechError != null ? speechError : voiceError;
        problemView.setVisibility(problem == null ? View.GONE : View.VISIBLE);
        if (problem != null) setText(problemView,problem);
        permissionButton.setVisibility(!cameraGranted() && preferences!=null && preferences.getBoolean("cameraAsked",false) && !pendingStart ? View.VISIBLE : View.GONE);
        permissionButton.setText(permissionPermanentlyDenied() ? R.string.open_settings : R.string.allow_camera);
        retryButton.setVisibility(!loading && (modelError != null || speechError != null) ? View.VISIBLE : View.GONE);
        retryButton.setText(detector == null ? R.string.retry_model : R.string.speech_settings);
        startButton.setEnabled(detector != null && !loading);
        startButton.setContentDescription(running || starting ? "Pause camera" : "Open camera");
        if (voiceButton != null) {
            voiceButton.setText(voiceEnabled ? R.string.voice_disable : R.string.voice_enable);
            ViewCompat.setStateDescription(voiceButton,voiceEnabled ? "Voice activation enabled" : "Voice activation disabled");

        }
        muteButton.setText(muted ? "Auto off" : "Auto on");
        muteButton.setContentDescription(muted ? "Automatic descriptions off. Enable" : "Automatic descriptions on. Disable");
        ViewCompat.setStateDescription(muteButton, muted ? "Automatic alerts muted" : "Automatic alerts enabled");

        placeholder.setVisibility(running ? View.GONE : View.VISIBLE);
        preview.setVisibility(running ? View.VISIBLE : View.INVISIBLE);
    }
    private static void setText(TextView view, String text) {
        if (view!=null && !text.contentEquals(view.getText())) view.setText(text);
    }
    private static String readable(Exception error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
    private static void closeDetector(YoloDetector value) {
        try { value.close(); } catch (Exception ignored) { /* Activity is already closing. */ }
    }
    private void openAppSettings() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:" + getPackageName())));
    }
    private void openSpeechSettings() {
        try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
        catch (ActivityNotFoundException error) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }
    @Override protected void onStart() {
        super.onStart(); main.removeCallbacks(watchdog); main.post(watchdog);
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (speechError != null) createSpeech();
        render();
        if(returnedCommand!=null) { String command=returnedCommand;returnedCommand=null;handleCommand(command); }
        requestStartupPermissions();
        if (pendingStart) requestCameraStart();
        reconcileVoice();

    }
    /** One first-launch batch; Android presents each permission group sequentially. */
    private void requestStartupPermissions() {
        if(startupPermissionsInFlight || preferences.getBoolean("startupPermissionsAsked",false))return;
        List<String> missing=new ArrayList<>();
        for(String permission:new String[]{Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO,
                Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.SEND_SMS,Manifest.permission.CALL_PHONE}) {
            if(ContextCompat.checkSelfPermission(this,permission)!=PackageManager.PERMISSION_GRANTED)missing.add(permission);
        }
        // Android 12+ expects COARSE alongside FINE when requesting precise access.
        if(Build.VERSION.SDK_INT>=31 && missing.contains(Manifest.permission.ACCESS_FINE_LOCATION) && !missing.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        SharedPreferences.Editor editor=preferences.edit().putBoolean("startupPermissionsAsked",true).putBoolean("voiceSetupAsked",true);
        if(missing.contains(Manifest.permission.CAMERA))editor.putBoolean("cameraAsked",true);
        editor.apply();
        if(missing.isEmpty()){finishStartupPermissions();return;}
        startupPermissionsInFlight=true;
        if(voice!=null)voice.setActive(false);
        startupPermissionLauncher.launch(missing.toArray(new String[0]));
    }
    private void finishStartupPermissions() {
        if(!preferences.contains("voiceEnabled")) {
            voiceEnabled=ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
            preferences.edit().putBoolean("voiceEnabled",voiceEnabled).apply();
        }
        render();reconcileVoice();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean("startupPermissionsInFlight",startupPermissionsInFlight);
        super.onSaveInstanceState(out);
    }
    @Override protected void onPause() {
        resumed = false; main.removeCallbacks(resumeVoice);
        if(gemini!=null)gemini.stop();
        if (voice != null) voice.setActive(false);
        super.onPause();
    }
    @Override protected void onStop() {
        main.removeCallbacks(watchdog); if(sos!=null)sos.cancel();if(locationFeature!=null)locationFeature.cancel();
        boolean awaitingCamera=pendingStart && cameraPermissionInFlight;
        stopCamera();pendingStart=awaitingCamera;super.onStop();
    }
    @Override protected void onDestroy() {
        if(gemini!=null)gemini.close();
        if(locationFeature!=null)locationFeature.close();
        destroyed = true; dismissPanels(); if(sos!=null)sos.close(); main.removeCallbacks(watchdog);
        main.removeCallbacks(resumeVoice);
        if (voice != null) voice.close();
        if (speech != null) speech.close();
        YoloDetector loaded = detector; detector = null;
        executor.execute(() -> { if (loaded != null) closeDetector(loaded); });
        executor.shutdown();
        super.onDestroy();
    }

    private void requestCameraStart() {
        if (!resumed || destroyed || running || starting || startupPermissionsInFlight) return;
        pendingStart = true;
        if (detector == null) { status = "Preparing camera. Waiting for detector."; render(); return; }
        if (!cameraGranted()) {
            if (permissionPermanentlyDenied()) { pendingStart = false; openAppSettings(); }
            else { preferences.edit().putBoolean("cameraAsked",true).apply(); cameraPermissionInFlight=true; permissionLauncher.launch(Manifest.permission.CAMERA); }
            return;
        }
        startCamera();
    }
    private void reconcileVoice() {
        if (voice == null || destroyed) return;
        main.removeCallbacks(resumeVoice);
        boolean enabled = resumed && voiceEnabled && !voiceFailed && !startupPermissionsInFlight;
        voice.setOutputSpeaking(speech != null && speech.isSpeaking());
        if (enabled && ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            enabled = false; voiceStatus.setText("Microphone permission needed. Enable voice activation again.");
        }
        voice.setActive(enabled);
        if (!voiceEnabled) voiceStatus.setText(R.string.voice_off);

    }

}
