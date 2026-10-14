package org.blindassist.app.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.*;
import android.speech.tts.*;
import org.blindassist.core.AlertPriority;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.blindassist.app.AppPreferences;

/** Uses an installed offline English voice. Never falls back silently to a network voice. */
public final class SpeechOutput implements AutoCloseable {
    public interface Listener { void onProblem(String message); void onSpoken(String text); default void onActivity(boolean speaking) {} }
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final Map<String,String> pending = new ConcurrentHashMap<>();
    private TextToSpeech engine;
    private final Map<String,Runnable> completions = new ConcurrentHashMap<>();
    private boolean ready, closed, initialized;
    private long sequence;
    private final ArrayDeque<String> readingParts=new ArrayDeque<>();
    private boolean reading;
    private boolean resumable;
    private final org.blindassist.core.ReadingPosition readingPosition=new org.blindassist.core.ReadingPosition();
    private volatile String readingId;
    private volatile int partStart,partEnd;
    private final Runnable nextReading=() -> playReadingPart();
    private final AppPreferences preferences;
    public SpeechOutput(Context context, Listener listener) {
        preferences = new AppPreferences(context);
        this.listener = new Listener() {
            public void onProblem(String message){listener.onProblem(org.blindassist.core.SpokenText.localize(preferences.language(),message));}
            public void onSpoken(String text){listener.onSpoken(text);}
            public void onActivity(boolean speaking){listener.onActivity(speaking);}
        };
        engine = new TextToSpeech(context.getApplicationContext(), status -> main.post(() -> initialize(status)));
    }
    private void initialize(int status) {
        if (closed) return;
        if (status != TextToSpeech.SUCCESS) { listener.onProblem("Speech is unavailable. Open speech settings."); return; }
        initialized=true;
        List<Voice> voices = new ArrayList<>();
        if (engine.getVoices() != null) for (Voice voice : engine.getVoices())
            if ((!"en".equals(preferences.language()) || !voice.isNetworkConnectionRequired()) && preferences.language().equals(voice.getLocale().getLanguage())
                && (voice.getFeatures() == null || !voice.getFeatures().contains("notInstalled"))) voices.add(voice);
        voices.sort(Comparator.comparing(Voice::isNetworkConnectionRequired).thenComparing(Comparator.comparingInt(Voice::getQuality).reversed()).thenComparing(Voice::getName));
        if (voices.isEmpty() || engine.setVoice(voices.get(0)) == TextToSpeech.ERROR) {
            listener.onProblem("Install an offline voice for " + preferences.language() + " in Android speech settings, or choose another language."); return;
        }
        engine.setSpeechRate(preferences.speed());
        engine.setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {
                if (id == null) return;
                main.post(() -> {
                    String text = pending.get(id);
                    if (!closed && text != null) listener.onSpoken(text);
                });
            }
            @Override public void onRangeStart(String id,int start,int end,int frame) {
                if(id!=null && id.equals(readingId))readingPosition.advance(partStart+start);
            }
            @Override public void onDone(String id) {
                Runnable completion=id==null?null:completions.remove(id);
                if(completion!=null)main.post(()->{if(!closed)completion.run();});
                if(id!=null && id.startsWith("reader-")) {
                    main.post(() -> {
                        if(!id.equals(readingId))return;
                        readingPosition.advance(partEnd);readingId=null;pending.remove(id);
                        if(readingPosition.complete()) { reading=false;listener.onActivity(false); }
                        else if(reading)main.postDelayed(nextReading,100);
                    });return;
                }
                if (id != null && id.startsWith("observation-") && org.blindassist.app.BuildConfig.DEBUG)
                    android.util.Log.d("TrivexSpeech", "Completed: " + id);
                if (id != null) pending.remove(id); notifyIdle();
            }
            @Override public void onStop(String id, boolean interrupted) {
                if(id!=null)completions.remove(id);
                if (id != null && id.startsWith("observation-") && org.blindassist.app.BuildConfig.DEBUG)
                    android.util.Log.d("TrivexSpeech", "Stopped: " + id + ", interrupted=" + interrupted);
                if (id != null) pending.remove(id); notifyIdle();
            }
            @Override @Deprecated public void onError(String id) {
                if(id!=null)completions.remove(id);
                if(id!=null && id.startsWith("reader-")) {
                    main.post(() -> {
                        if(!id.equals(readingId))return;
                        readingId=null;reading=false;pending.remove(id);listener.onActivity(false);
                        listener.onProblem("Reading interrupted. Say start reading to retry.");
                    });return;
                }
                if (id != null) pending.remove(id); notifyIdle();
                main.post(() -> { if (!closed) listener.onProblem("Speech stopped unexpectedly. Open speech settings."); });
            }
        });
        ready = true;
        listener.onProblem(null);
    }
    public boolean speak(String text, AlertPriority priority, boolean requested) {
        return speak(text,priority,requested,null);
    }
    public boolean speak(String text, AlertPriority priority, boolean requested, Runnable completed) {
        text=org.blindassist.core.SpokenText.localize(preferences.language(),text);
        if (closed || !ready || text == null || text.isEmpty()) return false;
        if (!requested && priority == AlertPriority.INFO && isSpeaking()) return false;
        String id = "observation-" + ++sequence;
        completions.clear();
        if(completed!=null)completions.put(id,completed);
        pending.clear(); pending.put(id,text);
        listener.onActivity(true);
        if (engine.speak(text,TextToSpeech.QUEUE_FLUSH,null,id) == TextToSpeech.ERROR) {
            completions.remove(id); pending.remove(id); notifyIdle(); listener.onProblem("Speech could not start. Open speech settings."); return false;
        }
        return true;
    }
    public boolean isSpeaking() { return !pending.isEmpty() || (engine != null && engine.isSpeaking()); }
    public void applyPreferences() { if (!closed && initialized) { stop(); ready=false; initialize(TextToSpeech.SUCCESS); } }
    public boolean isReading() { return reading; }
    public boolean readDocument(String text) { return readDocument(text,12000); }
    public boolean readDocument(String text,int characterLimit) {
        if(closed || !ready || text==null || text.trim().isEmpty())return false;
        stop();int maximum=Math.min(text.length(),characterLimit);
        for(int start=0;start<maximum;) {
            int end=Math.min(start+280,maximum);
            if(end<maximum) {
                int space=text.lastIndexOf(' ',end);
                if(space>start+100)end=space;
                if(Character.isHighSurrogate(text.charAt(end-1)))end--;
            }
            readingParts.add(text.substring(start,end));start=end;
        }
        reading=true;playReadingPart();return reading || !pending.isEmpty();
    }
    private void playReadingPart() {
        if(closed || !reading)return;
        if(resumable){playResumablePart();return;}
        if(readingParts.isEmpty()) { reading=false;return; }
        if(isSpeaking()) { main.postDelayed(nextReading,500);return; }
        String part=readingParts.removeFirst();
        if(!speak(part,AlertPriority.INFO,true)) { reading=false;readingParts.clear(); }
    }
    /** Used only by Reading Mode; other narration retains its existing queue behavior. */
    public boolean readResumableDocument(String text) {
        if(closed || !ready)return false;
        if(resumable && reading)return true;
        if(!resumable)stop();
        resumable=true;readingPosition.select(text);
        if(readingPosition.complete())return false;
        reading=true;playResumablePart();return reading;
    }
    private void playResumablePart() {
        if(!reading || !resumable || closed || readingId!=null)return;
        String document=readingPosition.text();partStart=readingPosition.position();
        if(partStart>=document.length()){reading=false;return;}
        int end=Math.min(document.length(),partStart+80);
        int newline=document.indexOf('\n',partStart);
        if(newline>=partStart && newline<end)end=newline+1;
        else if(end<document.length()) {
            int space=document.lastIndexOf(' ',end);if(space>partStart)end=space+1;
            if(Character.isHighSurrogate(document.charAt(end-1)))end--;
        }
        partEnd=end;String value=document.substring(partStart,end);
        if(value.trim().isEmpty()){readingPosition.advance(end);main.post(nextReading);return;}
        String id="reader-"+(++sequence);readingId=id;pending.put(id,value);listener.onActivity(true);
        if(engine.speak(value,TextToSpeech.QUEUE_FLUSH,null,id)==TextToSpeech.ERROR) {
            pending.remove(id);readingId=null;reading=false;listener.onActivity(false);listener.onProblem("Speech could not start.");
        }
    }
    public void pauseDocument() {
        if(!resumable){stop();return;}
        reading=false;readingId=null;main.removeCallbacks(nextReading);pending.clear();
        if(engine!=null)engine.stop();listener.onActivity(false);
    }
    public int readingPosition() { return readingPosition.position(); }
    public String readingText(){return readingPosition.text();}
    public void restoreReading(String text,int offset){pauseDocument();readingPosition.restore(text,offset);resumable=!readingPosition.text().isEmpty();}
    public boolean prepareReading(String text){
        if(reading)return false;
        // A paused document owns its cursor. Camera movement must not replace it.
        if(readingPosition.position()>0&&!readingPosition.complete())return false;
        if(!readingPosition.text().isEmpty()&&!org.blindassist.core.ReadingPosition.samePage(readingPosition.text(),text)){stop();readingPosition.restore(text,0);resumable=true;return true;}
        return false;
    }
    public void applyReadingPreferences(){String text=readingPosition.text();int offset=readingPosition.position();applyPreferences();restoreReading(text,offset);}
    public void queueStatus(String text) {
        text=org.blindassist.core.SpokenText.localize(preferences.language(),text);
        if(closed || !ready || text==null || text.isEmpty())return;
        String id="status-"+(++sequence);pending.put(id,text);listener.onActivity(true);
        if(engine.speak(text,TextToSpeech.QUEUE_ADD,null,id)==TextToSpeech.ERROR) { pending.remove(id);notifyIdle();listener.onProblem("Speech could not start."); }
    }
    private void notifyIdle() { main.post(() -> {
        if(!closed && pending.isEmpty()) {
            listener.onActivity(false);
            if(reading && !resumable) { main.removeCallbacks(nextReading);if(readingParts.isEmpty())reading=false;else main.postDelayed(nextReading,2500); }
        }
    }); }
    public void stop() { completions.clear(); reading=false;readingId=null;resumable=false;readingPosition.clear();readingParts.clear();main.removeCallbacks(nextReading);pending.clear(); if (engine != null) engine.stop(); listener.onActivity(false); }
    @Override public void close() {
        closed = true; ready = false; stop();
        if (engine != null) { engine.shutdown(); engine = null; }
    }
}
