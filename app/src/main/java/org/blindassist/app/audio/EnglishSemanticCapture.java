package org.blindassist.app.audio;
import android.content.*;
import android.os.*;
import android.speech.*;
import java.util.*;
/** One free-form retry after Vosk has released AudioRecord. Never runs beside Vosk. */
final class EnglishSemanticCapture implements AutoCloseable {
    interface Listener {void text(String text);void failed();}
    private SpeechRecognizer recognizer;private boolean closed;private int attempt;
    private final Context context;private final Listener listener;private boolean device;private final Handler main=new Handler(Looper.getMainLooper());
    EnglishSemanticCapture(Context context,Listener listener) {
        this.context=context;this.listener=listener;
        device=Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(context);start();
    }
    private void start() {
        final int token=++attempt;
        try {
            recognizer=device&&Build.VERSION.SDK_INT>=31?SpeechRecognizer.createOnDeviceSpeechRecognizer(context):SpeechRecognizer.createSpeechRecognizer(context);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){} public void onBeginningOfSpeech(){} public void onRmsChanged(float x){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){} public void onEvent(int x,Bundle b){} public void onPartialResults(Bundle b){}
                public void onError(int code){if(!closed&&token==attempt){
                    if(device&&(code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE||code==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)){device=false;main.removeCallbacksAndMessages(null);recognizer.destroy();recognizer=null;start();return;}
                    close();listener.failed();}}
                public void onResults(Bundle b){if(!closed&&token==attempt){ArrayList<String> texts=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);close();if(texts==null||texts.isEmpty())listener.failed();else listener.text(texts.get(0));}}
            });
            recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"en-IN").putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,false));
            main.postDelayed(()->{if(!closed){close();listener.failed();}},15000);
        } catch(RuntimeException failure){close();main.post(listener::failed);}
    }
    public void close(){if(closed)return;closed=true;main.removeCallbacksAndMessages(null);if(recognizer!=null){recognizer.cancel();recognizer.destroy();recognizer=null;}}
}
