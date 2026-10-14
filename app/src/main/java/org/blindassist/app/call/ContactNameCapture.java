package org.blindassist.app.call;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** One explicitly requested recognition of a saved contact name; never continuous listening. */
public final class ContactNameCapture implements AutoCloseable {
    public interface Listener {
        void onNames(List<String> names);
        void onFailure();
    }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private boolean closed, onDevice;
    private int attempt;

    public ContactNameCapture(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
        onDevice = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context);
    }

    public void start() { begin(); }

    private void begin() {
        if(closed)return;
        final int token = ++attempt;
        try {
            recognizer = onDevice && Build.VERSION.SDK_INT >= 31
                ? SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                : SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle parameters) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rms) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}
                @Override public void onEvent(int type, Bundle params) {}
                @Override public void onPartialResults(Bundle partial) {}
                @Override public void onError(int error) {
                    if(closed || token != attempt)return;
                    if(onDevice && (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                        || error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)) {
                        onDevice=false;
                        release();
                        begin();
                    } else fail();
                }
                @Override public void onResults(Bundle result) {
                    if(closed || token != attempt)return;
                    ArrayList<String> names=result==null?null:result.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    List<String> candidates=names==null? Collections.emptyList():new ArrayList<>(names);
                    close();
                    if(candidates.isEmpty())listener.onFailure();
                    else listener.onNames(candidates);
                }
            });
            Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,5);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false);
            recognizer.startListening(intent);
            main.postDelayed(()->{if(!closed && token==attempt)fail();},12000);
        } catch(RuntimeException error) {fail();}
    }

    private void fail() {
        if(closed)return;
        close();
        listener.onFailure();
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        if(recognizer!=null) {
            try {recognizer.cancel();recognizer.destroy();} catch(RuntimeException ignored) {}
            recognizer=null;
        }
    }

    @Override public void close() {
        if(closed)return;
        closed=true;
        release();
    }
}
