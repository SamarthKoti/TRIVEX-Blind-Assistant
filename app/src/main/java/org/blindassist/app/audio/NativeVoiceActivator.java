package org.blindassist.app.audio;

import android.content.*;
import android.os.*;
import android.speech.*;
import org.blindassist.core.*;
import java.util.*;

/** Foreground, selected-language system recognition. Owns the microphone only after Vosk stops. */
final class NativeVoiceActivator implements AutoCloseable {
    private final Context context;
    private final String language;
    private final boolean reader;
    private final OfflineVoiceActivator.Listener listener;
    private final Handler main=new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private boolean closed,paused,speaking,phoneInput,delivered,guideControls;
    private boolean pauseEcho;
    private void diagnostic(String event,AssistantCommand.Kind kind,boolean partial) {
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexNativeVoice",event+" kind="+kind+" phase="+(partial?"partial":"final"));
    }
    void setGuideControls(boolean enabled){guideControls=enabled;}
    private String output="",digits="",lastCommand="";
    private long echoUntil,lastCommandAt;
    private int attempt,errors;
    private final Runnable retry=this::listen;
    private final Runnable timeout=()->{cancelAttempt();schedule(500);};
    private final Runnable phoneTimeout=()->finishPhone();
    NativeVoiceActivator(Context context,String language,boolean reader,OfflineVoiceActivator.Listener listener) {
        this.context=context;this.language=language;this.reader=reader;this.listener=listener;
    }
    void start() {
        if(!SpeechRecognizer.isRecognitionAvailable(context)) { problem("Native voice recognition unavailable. Check Android speech services.");return; }
        try {
            recognizer=!useDefaultService&&Build.VERSION.SDK_INT>=31&&SpeechRecognizer.isOnDeviceRecognitionAvailable(context)?SpeechRecognizer.createOnDeviceSpeechRecognizer(context):SpeechRecognizer.createSpeechRecognizer(context);
            if(Build.VERSION.SDK_INT>=33) {
                recognizer.checkRecognitionSupport(intent(),context.getMainExecutor(),new RecognitionSupportCallback() {
                    @Override public void onSupportResult(RecognitionSupport support) {
                        if(closed)return;
                        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexNativeVoice","Support "+language+": online="+supported(support.getOnlineLanguages())+", installed="+supported(support.getInstalledOnDeviceLanguages()));
                        listen();
                    }
                    @Override public void onError(int error) { if(!closed)listen(); }
                });
                main.postDelayed(retry,3000); // Some providers never return capability callbacks.
            } else listen();
        } catch(RuntimeException error) { problem("Native voice recognition unavailable. Check Android speech services."); }
    }
    private boolean supported(List<String> languages) { for(String value:languages)if(value.equals(language)||value.startsWith(language+"-"))return true;return false; }
    private Intent intent() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,language+"-IN")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
    }
    private boolean listening,useDefaultService;
    private void listen() {
        main.removeCallbacks(retry);
        if(closed||paused||recognizer==null||listening||(phoneInput&&speaking))return;
        final int token=++attempt;delivered=false;pauseEcho=false;listening=true;
        recognizer.setRecognitionListener(new RecognitionListener() {
            private boolean valid(){return !closed&&token==attempt;}
            @Override public void onReadyForSpeech(Bundle p){if(valid()){diagnostic("Microphone ready",AssistantCommand.Kind.NONE,false);listener.onState(SpokenText.localize(language,"Native commands ready."));}}
            @Override public void onBeginningOfSpeech(){}
            @Override public void onRmsChanged(float rms){}
            @Override public void onBufferReceived(byte[] buffer){}
            @Override public void onEndOfSpeech(){}
            @Override public void onEvent(int type,Bundle params){}
            @Override public void onPartialResults(Bundle results){if(valid())accept(results,true);}
            @Override public void onResults(Bundle results){if(valid()){errors=0;listening=false;main.removeCallbacks(timeout);accept(results,false);schedule(250);}}
            @Override public void onError(int code) {
                if(!valid())return;listening=false;main.removeCallbacks(timeout);
                if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexNativeVoice","Recognition "+language+" error="+code);
                if((code==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED||code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) && !useDefaultService && Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) { useDefaultService=true;attempt++;recognizer.destroy();recognizer=null;start();return; }
                if(code==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED||code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) { problem("Selected speech language unavailable. Check Android speech services.");return; }
                if(code==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS){problem("Microphone permission missing");return;}
                if(code==SpeechRecognizer.ERROR_NO_MATCH||code==SpeechRecognizer.ERROR_SPEECH_TIMEOUT){schedule(350);return;}
                if(++errors>=3){problem("Voice connection interrupted. Check internet and enable voice again.");return;}
                schedule(code==SpeechRecognizer.ERROR_TOO_MANY_REQUESTS?15000:1500*errors);
            }
        });
        try { recognizer.startListening(intent());main.postDelayed(timeout,30000); }
        catch(RuntimeException error){listening=false;problem("Native voice recognition unavailable. Check Android speech services.");}
    }
    private void accept(Bundle results,boolean partial) {
        if(closed||paused)return;
        ArrayList<String> texts=results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if(texts==null||texts.isEmpty())return;
        String raw=CommandRegistry.normalize(texts.get(0));
        String command=CommandRegistry.nativeCanonical(raw,language);if(partial && command.equals("stop"))return;
        if(guideControls && command.isEmpty())command=GuideVoiceControl.command(raw,language);
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        diagnostic("Recognized",kind,partial);
        boolean recentSpeech=speaking||SystemClock.elapsedRealtime()<echoUntil;
        if(kind==AssistantCommand.Kind.PAUSE && recentSpeech && CommandRegistry.normalize(output).toLowerCase(Locale.ROOT).contains(raw.toLowerCase(Locale.ROOT)))pauseEcho=true;
        if(kind==AssistantCommand.Kind.PAUSE && pauseEcho){diagnostic("Rejected echo",kind,partial);return;}
        if(delivered&&!VoiceCommandPolicy.canInterruptPending(command,lastCommand,partial)&&!(reader&&ReadingVoiceControl.canInterruptPending(command,lastCommand))){diagnostic("Rejected pending_utterance",kind,partial);return;}
        if(reader&&ReadingVoiceControl.echo(command,output,speaking||SystemClock.elapsedRealtime()<echoUntil))return;
        boolean interruption=kind==AssistantCommand.Kind.CANCEL_CONTACT_CALL||kind==AssistantCommand.Kind.GUIDE_STOP||kind==AssistantCommand.Kind.STOP_READING||kind==AssistantCommand.Kind.CANCEL||kind==AssistantCommand.Kind.STOP_SPEAKING||kind==AssistantCommand.Kind.BACK_HOME;
        if(partial && kind==AssistantCommand.Kind.GUIDE_STOP) {
            if(!guideControls||reader)return;
        } else if(partial&&!interruption){diagnostic("Rejected requires_final",kind,true);return;}
        boolean echo=speaking||SystemClock.elapsedRealtime()<echoUntil;
        if(echo&&!interruption&&(phoneInput||kind==AssistantCommand.Kind.OPEN_LOCATION||kind==AssistantCommand.Kind.SHOW_LOCATION||CommandRegistry.normalize(output).contains(raw))){diagnostic("Rejected echo",kind,partial);return;}
        float[] scores=results.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES);
        float score=scores!=null&&scores.length>0?scores[0]:-1;
        if(kind==AssistantCommand.Kind.CONFIRM_CONTACT_CALL && (partial || recentSpeech || !VoiceCommandPolicy.confidence(kind,score,score)))return;
        if(kind!=AssistantCommand.Kind.CANCEL_CONTACT_CALL && score>=0&&score<.70f){diagnostic("Rejected confidence",kind,partial);return;}
        if(phoneInput&&command.isEmpty()&&!partial) {
            String number=CommandRegistry.nativeDigits(raw,language);
            if(!number.matches("\\+?[0-9 ()-]+"))return;
            digits+=number.replaceAll("[ ()-]","");
            main.removeCallbacks(phoneTimeout);main.postDelayed(phoneTimeout,AssistantCommand.normalizePhone(digits).isEmpty()?15000:2500);return;
        }
        if(kind==AssistantCommand.Kind.NONE && !partial && !echo && !phoneInput) { delivered=true;listener.onUnrecognized(raw);return; }
        if(!VoiceCommandPolicy.available(kind,reader)){diagnostic("Rejected unavailable",kind,partial);return;}
        if((kind==AssistantCommand.Kind.EMERGENCY||kind==AssistantCommand.Kind.CALL||kind==AssistantCommand.Kind.LOCATION||kind==AssistantCommand.Kind.CONTACT||kind==AssistantCommand.Kind.SAVE_CONTACT)&&score<.75f)return;
        long now=SystemClock.elapsedRealtime();
        if(command.equals(lastCommand)&&now-lastCommandAt<1200)return;
        lastCommand=command;lastCommandAt=now;delivered=true;
        if(kind==AssistantCommand.Kind.ADD_PHONE_NUMBER||kind==AssistantCommand.Kind.CHANGE_PHONE_NUMBER) {
            phoneInput=true;digits="";main.removeCallbacks(phoneTimeout);main.postDelayed(phoneTimeout,30000);
        } else if(interruption){phoneInput=false;digits="";main.removeCallbacks(phoneTimeout);}
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexNativeVoice","Accepted "+language+" "+kind+" partial="+partial);
        diagnostic("Dispatched",kind,partial);listener.onCommand(command);
    }
    private void finishPhone() {
        if(closed||!phoneInput)return;
        phoneInput=false;String number=AssistantCommand.normalizePhone(digits);digits="";
        listener.onCommand("add phone number "+(number.isEmpty()?"invalid":number));
    }
    void setOutputText(String text){output=text==null?"":text;}
    void setOutputSpeaking(boolean value) {
        if(speaking&&!value)echoUntil=SystemClock.elapsedRealtime()+800;
        speaking=value;
        if(phoneInput){if(value)cancelAttempt();else schedule(200);}
    }
    void setPaused(boolean value){if(paused==value)return;paused=value;if(value)cancelAttempt();else schedule(100);}
    private void schedule(long delay){main.removeCallbacks(retry);if(!closed&&!paused)main.postDelayed(retry,delay);}
    private void cancelAttempt(){attempt++;listening=false;diagnostic("Microphone not_ready",AssistantCommand.Kind.NONE,false);main.removeCallbacks(timeout);if(recognizer!=null)recognizer.cancel();}
    private void problem(String message){close();listener.onProblem(SpokenText.localize(language,message));}
    @Override public void close(){if(closed)return;closed=true;main.removeCallbacksAndMessages(null);cancelAttempt();if(recognizer!=null){recognizer.destroy();recognizer=null;}}
}
