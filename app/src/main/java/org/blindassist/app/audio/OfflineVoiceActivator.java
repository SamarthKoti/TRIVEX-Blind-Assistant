package org.blindassist.app.audio;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import androidx.core.content.ContextCompat;
import org.json.*;
import org.vosk.*;
import org.vosk.android.*;
import org.blindassist.core.AssistantCommand;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Bundled recognition; native startup/shutdown stay off the UI thread. No audio files. */
public final class OfflineVoiceActivator implements AutoCloseable {
    public interface Listener {
        void onState(String message);
        void onCommand(String command);
        void onProblem(String message);
    }
    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicLong generation = new AtomicLong();
    // Owned by worker; request state is owned by the main thread.
    private Model model;
    private Recognizer recognizer;
    private SpeechService service;
    private ReadingVoiceStream readingService;
    private boolean requested;
    private volatile boolean paused;
    private volatile boolean closed;
    private volatile boolean readingControls;
    private String lastPartial="";
    private long lastPartialTime;
    public void setReadingControls(boolean enabled) { readingControls=enabled; }

    public OfflineVoiceActivator(Context context, Listener listener) {
        this.context = context.getApplicationContext(); this.listener = listener;
    }
    public void setActive(boolean active) {
        if (closed || active == requested) return;
        requested = active;
        final long token = generation.incrementAndGet();
        if (active) listener.onState("Preparing offline voice activation");
        worker.execute(() -> {
            releaseRecording();
            if (!active || !valid(token)) return;
            try {
                if (model == null) model = new Model(StorageService.sync(context,"voice-model","voice"));
                if (!valid(token)) return;
                if (ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                    throw new SecurityException("Microphone permission missing");
                org.json.JSONArray grammar=new org.json.JSONArray();
                for(String phrase:new String[]{"back to home","start reading","take snapshot","click photo","stop reading","open object detection mode","how to use","open camera","start camera","pause camera","close camera","stop detection","open reading mode","start reading mode","reading mode","open settings","open s o s","s o s call","s o s location","location","current location","my home address","set home location","emergency","emergency call","emergency location","cancel","cancel s o s","stop speaking","auto on","auto off","mute automatic alerts","mute alerts","enable automatic alerts","describe surroundings","disable voice activation","set emergency number","plus","zero","one","two","three","four","five","six","seven","eight","nine","[unk]"})grammar.put(phrase);
                for(String language:new String[]{"english","hindi","canada","marathi","telugu","three"}) { grammar.put("change the language to "+language);grammar.put("change language to "+language); }
                for(String speed:new String[]{"zero point seven five","one","one point two five","one point five","two"}) { grammar.put("fix to "+speed);grammar.put("fix to "+speed+" times"); }
                recognizer = new Recognizer(model,16000f,grammar.toString());
                recognizer.setWords(true);
                if(readingControls)readingService=new ReadingVoiceStream(context,recognizer);
                else service = new SpeechService(recognizer,16000f);
                if (!valid(token)) { releaseRecording(); return; }
                RecognitionListener recognitionListener=new RecognitionListener() {
                    @Override public void onPartialResult(String result) {
                        if(!readingControls || !valid(token) || paused)return;
                        try {
                            String command=org.blindassist.core.ReadingVoiceControl.command(new JSONObject(result).optString("partial"));
                            if(command.isEmpty())return;
                            main.post(() -> {
                                if(!valid(token) || paused)return;
                                long now=android.os.SystemClock.elapsedRealtime();
                                if(command.equals(lastPartial) && now-lastPartialTime<1500)return;
                                lastPartial=command;lastPartialTime=now;
                                listener.onCommand(command);
                                if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReadingVoice","Partial control: "+command);
                                worker.execute(() -> { if(valid(token)){if(service!=null)service.reset();if(readingService!=null)readingService.reset();} });
                            });
                        } catch(JSONException ignored) { }
                    }
                    @Override public void onFinalResult(String ignored) { /* shutdown must not activate */ }
                    @Override public void onResult(String result) {
                        if (!valid(token) || paused) return;
                        try {
                            JSONObject parsed = new JSONObject(result);
                            JSONArray words = parsed.optJSONArray("result");
                            double confidence = words == null || words.length() == 0 ? 0 : 1;
                            if (words != null) for (int i=0;i<words.length();i++)
                                confidence = Math.min(confidence,words.getJSONObject(i).optDouble("conf",0));
                            String command=parsed.optString("text");
                            if (Double.isFinite(confidence) && confidence>=.75 && confidence<=1 && AssistantCommand.parse(command).kind!=AssistantCommand.Kind.NONE) {
                                if(readingControls)main.post(() -> {
                                    if(valid(token) && !(command.equals(lastPartial) && android.os.SystemClock.elapsedRealtime()-lastPartialTime<1500))listener.onCommand(command);
                                });
                                else listener.onCommand(command);
                            }
                        } catch (JSONException ignored) { /* Invalid results cannot activate anything. */ }
                    }
                    @Override public void onError(Exception error) { reportFailure(token); }
                    @Override public void onTimeout() { reportFailure(token); }
                };
                if(readingService!=null){readingService.setPause(paused);readingService.startListening(recognitionListener);}
                else {service.startListening(recognitionListener);if(paused)service.setPause(true);}
                main.post(() -> { if (valid(token)) listener.onState("Offline commands ready Â· English phrases"); });
            } catch (Exception | LinkageError error) {
                releaseRecording(); main.post(() -> reportFailure(token));
            }
        });
    }
    public void whenStopped(Runnable callback) {
        if(closed)return;
        worker.execute(() -> main.post(() -> { if(!closed && !requested)callback.run(); }));
    }
    private boolean valid(long token) { return !closed && token == generation.get(); }
    public void setPaused(boolean value) {
        if(closed || paused==value)return;
        paused=value;
        worker.execute(() -> { if(service!=null) { service.setPause(value); if(!value)service.reset(); } if(readingService!=null)readingService.setPause(value); });
    }
    private void reportFailure(long token) {
        if (!valid(token)) return;
        setActive(false);
        listener.onProblem("Voice activation unavailable. Use Open camera or double tap; enable voice again to retry.");
    }
    private void releaseRecording() {
        if(readingService!=null){readingService.shutdown();readingService=null;}
        if (service != null) { service.cancel(); service.shutdown(); service = null; }
        if (recognizer != null) { recognizer.close(); recognizer = null; }
    }
    @Override public void close() {
        if (closed) return;
        closed = true; generation.incrementAndGet();
        worker.execute(() -> {
            releaseRecording();
            if (model != null) { model.close(); model = null; }
        });
        worker.shutdown();
    }
}
