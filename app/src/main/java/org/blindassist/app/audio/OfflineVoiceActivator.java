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
import org.blindassist.core.VoiceCommandPolicy;
import org.blindassist.core.ContactVoicePolicy;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Bundled recognition; native startup/shutdown stay off the UI thread. No audio files. */
public final class OfflineVoiceActivator implements AutoCloseable {
    public interface Listener {
        void onState(String message);
        void onCommand(String command);
        void onProblem(String message);
        default void onUnrecognized(String text) {}
        default void onFeedback(String message) { onState(message); }
    }
    private final Context context;
    private final Listener listener;
    private final android.content.SharedPreferences preferences;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener languageChanged;
    private NativeVoiceActivator nativeVoice;
    private EnglishSemanticCapture englishCapture;
    private boolean englishFallback;
    private long lastFallback;
    private final java.util.concurrent.ThreadPoolExecutor semanticWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new java.util.concurrent.ArrayBlockingQueue<>(1),new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    private org.blindassist.app.intent.SemanticIntentEngine semanticEngine;
    private final AtomicLong semanticGeneration=new AtomicLong();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicLong generation = new AtomicLong();
    // Owned by worker; request state is owned by the main thread.
    private Model model;
    private Recognizer recognizer;
    private SpeechService service;
    private ReadingVoiceStream readingService;
    private boolean requested;
    private volatile boolean microphoneReady;
    private boolean contactConfirmationPending,contactRepliesArmed;
    private long contactSessionToken=-1;
    public boolean isContactMicrophoneReady() {
        return contactConfirmationPending && contactSessionToken==generation.get()
            && isMicrophoneReady() && !outputSpeaking && android.os.SystemClock.elapsedRealtime()>=outputHoldUntil;
    }
    public void setContactConfirmationPending(boolean pending) {
        if(contactConfirmationPending==pending)return;
        contactConfirmationPending=pending;contactRepliesArmed=false;contactSessionToken=-1;
        diagnostic(pending?"Contact dialog pending":"Contact dialog cleared",AssistantCommand.Kind.NONE,false);
        // Restore normal grammar AND invalidate the final following an accepted partial cancel.
        // Otherwise that final "cancel" could enter the SOS path and stop the acknowledgement.
        if(!pending && requested) {
            setActive(false);setActive(true);
        }
    }
    /** Called only after the announcement's successful completion. Discard all prompt audio. */
    public void prepareContactListening() {
        if(!contactConfirmationPending || !requested || paused || closed || outputSpeaking
            || android.os.SystemClock.elapsedRealtime()<outputHoldUntil || contactSessionToken==generation.get())return;
        setActive(false);setActive(true);
        contactSessionToken=generation.get();contactRepliesArmed=false;
        diagnostic("Contact fresh microphone session requested",AssistantCommand.Kind.NONE,false);
    }
    public void armContactReplies() {
        contactRepliesArmed=isContactMicrophoneReady();
        diagnostic(contactRepliesArmed?"Contact replies armed":"Rejected contact microphone_not_ready",AssistantCommand.Kind.NONE,false);
    }
    private boolean contactResponse(String command,long token,boolean partial,double minimum,double average) {
        if(!contactConfirmationPending || !ContactVoicePolicy.isReply(command))return false;
        AssistantCommand.Kind kind=AssistantCommand.parse(command,true).kind;
        if(!valid(token) || paused){diagnostic("Rejected contact stale_or_paused",kind,partial);return true;}
        ContactVoicePolicy.Decision decision=ContactVoicePolicy.decide(command,true,
            contactRepliesArmed && isContactMicrophoneReady(),
            outputSpeaking || android.os.SystemClock.elapsedRealtime()<outputHoldUntil,partial,minimum,average);
        diagnostic("Contact response "+decision,kind,partial);
        if(decision==ContactVoicePolicy.Decision.CONFIRM || decision==ContactVoicePolicy.Decision.CANCEL) {
            semanticGeneration.incrementAndGet();
            // Direct canonical delivery avoids general utterance/phone-dictation/duplicate gates.
            listener.onCommand(decision==ContactVoicePolicy.Decision.CONFIRM?"confirm call":"cancel call");
        }
        return true;
    }
    public boolean isMicrophoneReady() { return requested && microphoneReady && !paused && !closed && !englishFallback; }
    private volatile boolean paused;
    private volatile boolean closed;
    private volatile boolean readingControls,realtimeControls,outputSpeaking,guideControls;
    private volatile String outputText="";
    private volatile long outputHoldUntil;
    private AssistantCommand.Kind readingEchoKind=AssistantCommand.Kind.NONE;
    private final java.util.Map<String,Long> diagnosticTimes=new java.util.HashMap<>();
    private void diagnostic(String event,AssistantCommand.Kind kind,boolean partial) {
        if(!org.blindassist.app.BuildConfig.DEBUG)return;
        String message=event+" kind="+kind+" phase="+(partial?"partial":"final");
        long now=android.os.SystemClock.elapsedRealtime();
        Long previous=diagnosticTimes.put(message,now);
        if(partial && previous!=null && now-previous<1000)return;
        android.util.Log.d("TrivexVoice",message);
    }
    private boolean canInterruptPending(String command,boolean partial) {
        return VoiceCommandPolicy.canInterruptPending(command,lastPartial,partial)
            || (readingControls && org.blindassist.core.ReadingVoiceControl.canInterruptPending(command,lastPartial));
    }
    private String partialCandidate="";
    private long partialSince;
    private final org.blindassist.core.VoiceUtterance utterance=new org.blindassist.core.VoiceUtterance();
    private final org.blindassist.core.PhoneDictation phoneDictation=new org.blindassist.core.PhoneDictation();
    private Runnable phoneFinish;
    private String commandGrammar;
    private boolean phoneGrammar;
    private void phoneGrammar(boolean enabled,long token) {
        if(phoneGrammar==enabled)return;
        phoneGrammar=enabled;
        org.json.JSONArray digits=new org.json.JSONArray();
        String[] names={"zero","one","two","three","four","five","six","seven","eight","nine","oh"};
        for(String first:names){digits.put(first);digits.put("plus "+first);for(String second:names)digits.put(first+" "+second);}
        digits.put("cancel");digits.put("back to home");
        String grammar=enabled?digits.toString():commandGrammar;
        worker.execute(()->{if(valid(token)&&readingService!=null){
            readingService.setGrammar(grammar,enabled);
            if(!enabled)readingService.setPause(paused);
        }});
    }
    public void setGuideControls(boolean enabled) { guideControls=enabled;if(nativeVoice!=null)nativeVoice.setGuideControls(enabled); }
    public void setRealtimeControls(boolean enabled) { realtimeControls=enabled; }
    public void setOutputSpeaking(boolean speaking) {
        if(outputSpeaking && !speaking)outputHoldUntil=android.os.SystemClock.elapsedRealtime()+800;
        outputSpeaking=speaking;
        if(speaking)semanticGeneration.incrementAndGet();
        if(nativeVoice!=null)nativeVoice.setOutputSpeaking(speaking);
        if(phoneGrammar)worker.execute(()->{if(readingService!=null)readingService.setPause(speaking);});
    }
    public void setOutputText(String text) { outputText=text==null?"":text;if(nativeVoice!=null)nativeVoice.setOutputText(outputText); }
    private String lastPartial="";
    private long lastPartialTime;
    public void setReadingControls(boolean enabled) { readingControls=enabled; }

    public OfflineVoiceActivator(Context context, Listener listener) {
        this.context = context.getApplicationContext(); this.listener = listener;
        semanticEngine=new org.blindassist.app.intent.SemanticIntentEngine(this.context);
        preferences=this.context.getSharedPreferences("accessibility",Context.MODE_PRIVATE);
        languageChanged=(data,key)->{if("language".equals(key))main.post(()->{if(requested&&!closed){setActive(false);setActive(true);}});};
        preferences.registerOnSharedPreferenceChangeListener(languageChanged);
    }
    public void setActive(boolean active) {
        if (closed || active == requested) return;
        microphoneReady=false;
        requested = active;semanticGeneration.incrementAndGet();
        if(englishCapture!=null){englishCapture.close();englishCapture=null;}englishFallback=false;
        if(nativeVoice!=null){nativeVoice.close();nativeVoice=null;}
        utterance.clear();readingEchoKind=AssistantCommand.Kind.NONE;partialCandidate="";lastPartial="";lastPartialTime=0;
        phoneDictation.clear();phoneGrammar=false;if(phoneFinish!=null)main.removeCallbacks(phoneFinish);
        final long token = generation.incrementAndGet();
        final String language=contactConfirmationPending?"en":preferences.getString("language","en");
        if (active) listener.onState(org.blindassist.core.SpokenText.localize(language,"Preparing voice activation."));
        worker.execute(() -> {
            releaseRecording();
            if (!active || !valid(token)) return;
            if(!"en".equals(language)) {
                main.post(()->{
                    if(!valid(token)||!requested)return;
                    nativeVoice=new NativeVoiceActivator(context,language,readingControls,new Listener() {
                        public void onState(String value){if(valid(token)){microphoneReady=true;listener.onState(value);}}
                        public void onCommand(String value){if(valid(token)&&!paused){
                            if(contactConfirmationPending && ContactVoicePolicy.isReply(value)) {
                                diagnostic("Rejected contact awaiting_fresh_session",AssistantCommand.parse(value,true).kind,false);return;
                            }
                            semanticGeneration.incrementAndGet();listener.onCommand(value);
                        }}
                        public void onProblem(String value){if(valid(token)){setActive(false);listener.onProblem(value);}}
                        public void onUnrecognized(String text){if(valid(token))semantic(text,token);}
                    });
                    nativeVoice.setGuideControls(guideControls);nativeVoice.setOutputText(outputText);nativeVoice.setOutputSpeaking(outputSpeaking);nativeVoice.setPaused(paused);nativeVoice.start();
                });return;
            }
            try {
                // Native grammar diagnostics can include saved names and out-of-vocabulary words.
                LibVosk.vosk_set_log_level(-10);
                if (model == null) model = new Model(StorageService.sync(context,"voice-model","voice"));
                if (!valid(token)) return;
                if (ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                    throw new SecurityException("Microphone permission missing");
                org.json.JSONArray grammar=new org.json.JSONArray();
                // While confirming a recipient, listen only for explicit answers.
                // Other commands and contact names substantially compete with these
                // short words in the full command grammar on a noisy phone.
                if(contactConfirmationPending && !readingControls) {
                    for(String reply:ContactVoicePolicy.CONFIRMATION_GRAMMAR)grammar.put(reply);
                } else {
                // Bundled Vosk is English-only; native aliases remain in CommandRegistry for a capable recognizer.
                grammar.put("features");grammar.put("feature");grammar.put("ask assistant");grammar.put("i got it");grammar.put("stop");grammar.put("got it");grammar.put("enough");grammar.put("speed up");grammar.put("slow down");
                grammar.put("open location");
                if(!readingControls) {
                    for(String phrase:new String[]{"call contact","enable contact calling","confirm call","cancel call","yes","no"})grammar.put(phrase);
                    if(contactConfirmationPending)for(String reply:ContactVoicePolicy.REPLIES)grammar.put(reply);
                    grammar.put("call [unk]");
                    for(String phrase:org.blindassist.app.call.ContactPhonebook.recognitionPhrases(context))grammar.put(phrase);
                }
                grammar.put("save contact");grammar.put("add phone number");grammar.put("change phone number");grammar.put("oh");
                for(String phrase:new String[]{"back to home","start reading","take snapshot","click photo","stop reading","open object detection mode","how to use","open camera","start camera","pause camera","close","close camera","stop detection","stop camera","camera off","open reading mode","start reading mode","reading mode","open settings","open s o s","s o s call","s o s location","location","current location","my home address","set home location","emergency","emergency call","emergency location","cancel","cancel s o s","stop speaking","auto on","auto off","mute automatic alerts","mute alerts","enable automatic alerts","unmute alerts","describe surroundings","disable voice activation","set emergency number","plus","zero","one","two","three","four","five","six","seven","eight","nine","[unk]"})grammar.put(phrase);
                for(String languageName:new String[]{"english","hindi","kannada","canada","marathi","telugu","telgu","three"}) { grammar.put("change the language to "+languageName);grammar.put("change language to "+languageName); }
                for(String speed:new String[]{"zero point seven five","one","one point two five","one point five","two"}) {
                    for(String suffix:new String[]{""," times"," x"," ex"})grammar.put("fix to "+speed+suffix);
                }
                } // normal voice-command grammar
                commandGrammar=grammar.toString();
                recognizer = new Recognizer(model,16000f,commandGrammar);
                recognizer.setWords(true);
                recognizer.setEndpointerMode(1); // Short commands; phone input retains the original timing.
                if(readingControls || realtimeControls)readingService=new ReadingVoiceStream(context,recognizer);
                else service = new SpeechService(recognizer,16000f);
                if (!valid(token)) { releaseRecording(); return; }
                RecognitionListener recognitionListener=new RecognitionListener() {
                    @Override public void onPartialResult(String result) {
                        if(!valid(token) || paused)return;
                        try {
                            String raw=new JSONObject(result).optString("partial").trim();
                            String interrupt=readingControls?org.blindassist.core.ReadingVoiceControl.command(raw):guideControls?org.blindassist.core.GuideVoiceControl.command(raw,"en"):"";
                            String command=interrupt.isEmpty()?raw:interrupt;
                            main.post(() -> {
                                if(!valid(token) || paused)return;
                                if(contactResponse(command,token,true,0,0))return;
                                AssistantCommand parsed=AssistantCommand.parse(command);
                                if(parsed.kind!=AssistantCommand.Kind.NONE)diagnostic("Recognized",parsed.kind,true);
                                if(parsed.kind==AssistantCommand.Kind.PAUSE)utterance.observePauseEcho(VoiceCommandPolicy.echo(command,outputText,outputSpeaking||android.os.SystemClock.elapsedRealtime()<outputHoldUntil));
                                if(utterance.delivered() && !canInterruptPending(command,true)){diagnostic("Rejected pending_utterance",parsed.kind,true);return;}
                                if(parsed.kind==AssistantCommand.Kind.PAUSE && utterance.pauseEcho()){diagnostic("Rejected echo",parsed.kind,true);return;}
                                if(readingControls&&org.blindassist.core.ReadingVoiceControl.echo(command,outputText,outputSpeaking||android.os.SystemClock.elapsedRealtime()<outputHoldUntil)){readingEchoKind=parsed.kind;return;}
                                if(readingControls&&parsed.kind==AssistantCommand.Kind.SNAPSHOT)return; // capture requires a final result
                                boolean guideStop=guideControls && !readingControls && parsed.kind==AssistantCommand.Kind.GUIDE_STOP;
                                if(command.equals("close") || command.equals("stop") || parsed.kind==AssistantCommand.Kind.SOS || parsed.kind==AssistantCommand.Kind.ASK_ASSISTANT || parsed.kind==AssistantCommand.Kind.DESCRIBE || !(VoiceCommandPolicy.fast(parsed.kind)||guideStop) || !VoiceCommandPolicy.available(parsed.kind,readingControls)) {partialCandidate="";if(parsed.kind!=AssistantCommand.Kind.NONE)diagnostic(command.equals("close")?"Rejected bare_close_wait_final":parsed.kind==AssistantCommand.Kind.SOS?"Rejected sos_wait_final":"Rejected requires_final_or_unavailable",parsed.kind,true);return;}
                                long now=android.os.SystemClock.elapsedRealtime();
                                if(!command.equals(partialCandidate)){partialCandidate=command;partialSince=now;}
                                boolean immediate=!interrupt.isEmpty() || guideStop || parsed.kind==AssistantCommand.Kind.CANCEL;
                                if(!immediate && now-partialSince<100)return;
                                deliver(command,token,true);
                            });
                        } catch(JSONException ignored) { }
                    }
                    @Override public void onFinalResult(String ignored) { /* shutdown must not activate */ }
                    @Override public void onResult(String result) {
                        if (!valid(token) || paused) return;
                        try {
                            JSONObject parsed = new JSONObject(result);
                            JSONArray words = parsed.optJSONArray("result");
                            double minimum=words==null||words.length()==0?0:1,average=0;
                            if(words!=null)for(int i=0;i<words.length();i++) {
                                double value=words.getJSONObject(i).optDouble("conf",0);minimum=Math.min(minimum,value);average+=value;
                            }
                            if(words!=null&&words.length()>0)average/=words.length();
                            String recognized=parsed.optString("text").trim();
                            String acknowledgement=guideControls?org.blindassist.core.GuideVoiceControl.command(recognized,"en"):"";
                            String command=acknowledgement.isEmpty()?recognized:acknowledgement;
                            AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
                            if(org.blindassist.app.BuildConfig.DEBUG && !command.isEmpty())android.util.Log.d("TrivexVoice","Final kind="+kind+" min="+Math.round(minimum*100)+" avg="+Math.round(average*100));
                            // Vosk can endpoint after the prefix/country code. Keep digit-only continuations.
                            if(!readingControls) {
                                final boolean accepted=VoiceCommandPolicy.confidence(kind,minimum,average);
                                final double wordMinimum=minimum,wordAverage=average;
                                main.post(()->{
                                    if(!valid(token)||paused)return;
                                    if(contactResponse(command,token,false,wordMinimum,wordAverage))return;
                                    partialCandidate="";
                                    boolean echoedPause=utterance.pauseEcho();
                                    if(utterance.finish() && !canInterruptPending(command,false)){diagnostic("Rejected pending_utterance",kind,false);return;}
                                    if(kind==AssistantCommand.Kind.PAUSE && echoedPause){diagnostic("Rejected echo_latched",kind,false);return;}
                                    if(!accepted)diagnostic("Rejected confidence",kind,false);
                                    // Background audio frequently produces confident NONE results.
                                    // Never relinquish the always-on microphone for unrequested free-form recognition.
                                    if(kind==AssistantCommand.Kind.ASK_ASSISTANT) {
                                        if(VoiceCommandPolicy.semanticRequested(kind,readingControls,phoneGrammar,
                                            outputSpeaking || android.os.SystemClock.elapsedRealtime()<outputHoldUntil,wordMinimum,wordAverage))beginEnglishFallback(token);
                                        else diagnostic("Rejected semantic_request",kind,false);
                                        return;
                                    }
                                    if(!phoneGrammar && !outputSpeaking && android.os.SystemClock.elapsedRealtime()>=outputHoldUntil
                                        && org.blindassist.core.ContactCallPolicy.needsNameCapture(command,wordMinimum,wordAverage)) {
                                        listener.onCommand("call contact");return;
                                    }
                                    if(phoneGrammar && outputSpeaking)return;
                                    if(phoneGrammar && org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexVoice","Phone result: words="+command.split(" ").length+" confidence="+Math.round(wordAverage*100)+" active="+phoneDictation.active()+" unknown="+command.contains("[unk]")+" digitsOnly="+command.matches("(?:(?:plus|zero|one|two|three|four|five|six|seven|eight|nine|oh)|[+0-9() -])+"));
                                    boolean phoneResult=phoneDictation.active() && wordAverage>=.50;
                                    if(!phoneResult && !(wordMinimum>=.50 && wordAverage>=.70)) {
                                        if(accepted)deliver(command,token,false);
                                        return;
                                    }
                                    if(VoiceCommandPolicy.echo(command,outputText,outputSpeaking || android.os.SystemClock.elapsedRealtime()<outputHoldUntil)){diagnostic("Rejected echo",kind,false);return;}
                                    if(phoneDictation.accept(command,android.os.SystemClock.elapsedRealtime())) {
                                        phoneGrammar(true,token);
                                        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexVoice","Phone input segment accepted; valid="+!AssistantCommand.parse(phoneDictation.command()).value.isEmpty());
                                        if(phoneFinish!=null)main.removeCallbacks(phoneFinish);
                                        if(kind==AssistantCommand.Kind.ADD_PHONE_NUMBER || kind==AssistantCommand.Kind.CHANGE_PHONE_NUMBER)
                                            deliver(command,token,false);
                                        phoneFinish=()->{
                                            String edit=phoneDictation.command();phoneDictation.clear();
                                            phoneGrammar(false,token);
                                            AssistantCommand.Kind editKind=AssistantCommand.parse(edit).kind;
                                            if(editKind==AssistantCommand.Kind.ADD_PHONE_NUMBER || editKind==AssistantCommand.Kind.CHANGE_PHONE_NUMBER)edit+=" invalid";
                                            if(!edit.isEmpty())deliver(edit,token,false);
                                        };
                                        boolean complete=!AssistantCommand.parse(phoneDictation.command()).value.isEmpty();
                                        main.postDelayed(phoneFinish,complete?2500:30000);
                                    } else if(accepted) {phoneGrammar(false,token);deliver(command,token,false);}
                                });
                                return;
                            }
                            final boolean accepted=VoiceCommandPolicy.confidence(kind,minimum,average);
                            main.post(()->{
                                if(!valid(token)||paused)return;
                                partialCandidate="";
                                boolean echoed=readingEchoKind!=AssistantCommand.Kind.NONE&&kind==readingEchoKind;readingEchoKind=AssistantCommand.Kind.NONE;
                                boolean echoedPause=utterance.pauseEcho();
                                if(utterance.finish()&&!canInterruptPending(command,false)){diagnostic("Rejected pending_utterance",kind,false);return;}
                                if(kind==AssistantCommand.Kind.PAUSE && echoedPause){diagnostic("Rejected echo_latched",kind,false);return;}
                                if(echoed)return;
                                // Reading must retain its microphone; unknown noise cannot start a 15-second handoff.
                                if(kind==AssistantCommand.Kind.ASK_ASSISTANT){diagnostic("Rejected unavailable_reader",kind,false);return;}
                                if(accepted)deliver(command,token,false);else diagnostic("Rejected confidence",kind,false);
                            });
                        } catch (JSONException ignored) { /* Invalid results cannot activate anything. */ }
                    }
                    @Override public void onError(Exception error) { reportFailure(token); }
                    @Override public void onTimeout() { reportFailure(token); }
                };
                if(readingService!=null){readingService.setPause(paused);readingService.startListening(recognitionListener,()->{
                    if(valid(token)){microphoneReady=true;if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexVoice","Microphone ready reader="+readingControls+" at="+android.os.SystemClock.elapsedRealtime());listener.onState("Offline commands ready");}
                });}
                else {service.startListening(recognitionListener);if(paused)service.setPause(true);}
                if(readingService==null)main.post(() -> { if (valid(token)) {microphoneReady=true;listener.onState("Offline commands ready Â· English phrases");} });
            } catch (Exception | LinkageError error) {
                releaseRecording(); main.post(() -> reportFailure(token));
            }
        });
    }
    private void deliver(String command,long token,boolean partial) {
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        if(!valid(token)||paused){diagnostic("Rejected inactive",kind,partial);return;}
        if(englishFallback){diagnostic("Rejected fallback_owns_microphone",kind,partial);return;}
        if(!VoiceCommandPolicy.available(kind,readingControls)){diagnostic("Rejected unavailable",kind,partial);return;}
        boolean recentSpeech=outputSpeaking||android.os.SystemClock.elapsedRealtime()<outputHoldUntil;
        if(kind==AssistantCommand.Kind.CONFIRM_CONTACT_CALL && (partial || recentSpeech)){diagnostic("Rejected confirmation_partial_or_speaker_tail",kind,partial);return;}
        if((readingControls&&org.blindassist.core.ReadingVoiceControl.echo(command,outputText,recentSpeech))
            || VoiceCommandPolicy.echo(command,outputText,recentSpeech)){diagnostic("Rejected echo",kind,partial);return;}
        long now=android.os.SystemClock.elapsedRealtime();
        if(command.equals(lastPartial)&&now-lastPartialTime<1200){diagnostic("Rejected duplicate",kind,partial);return;}
        lastPartial=command;lastPartialTime=now;partialCandidate="";
        if(partial)utterance.acceptPartial();
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexVoice","Accepted "+AssistantCommand.parse(command).kind+" via "+(partial?"partial":"final"));
        semanticGeneration.incrementAndGet();diagnostic("Dispatched",kind,partial);listener.onCommand(command);
        if(phoneGrammar && (AssistantCommand.parse(command).kind==AssistantCommand.Kind.CANCEL || AssistantCommand.parse(command).kind==AssistantCommand.Kind.BACK_HOME)) {
            phoneDictation.clear();if(phoneFinish!=null)main.removeCallbacks(phoneFinish);phoneGrammar(false,token);
        }
        // Let Vosk finish this utterance naturally; resetting asynchronously can erase the next one.
    }
    public void whenStopped(Runnable callback) {
        if(closed)return;
        worker.execute(() -> main.post(() -> { if(!closed && !requested)callback.run(); }));
    }
    private boolean valid(long token) { return !closed && token == generation.get(); }
    public void setPaused(boolean value) {
        if(closed || paused==value)return;
        paused=value;semanticGeneration.incrementAndGet();
        if(nativeVoice!=null)nativeVoice.setPaused(value);
        worker.execute(() -> { if(service!=null) { service.setPause(value); if(!value)service.reset(); } if(readingService!=null)readingService.setPause(value); });
    }
    private void semantic(String text,long token) {
        if(contactConfirmationPending){diagnostic("Rejected contact semantic_bypass",AssistantCommand.Kind.NONE,false);return;}
        if(!valid(token)||paused||outputSpeaking||android.os.SystemClock.elapsedRealtime()<outputHoldUntil)return;
        // Fixed parsing occurs again before inference, even for the free-form English capture.
        AssistantCommand fixed=AssistantCommand.parse(text);
        if(fixed.kind==AssistantCommand.Kind.CONFIRM_CONTACT_CALL)return;
        if(fixed.kind!=AssistantCommand.Kind.NONE){listener.onCommand(text);return;}
        final long job=semanticGeneration.incrementAndGet();
        semanticWorker.execute(()->{
            org.blindassist.core.SemanticCommandRouter.Result resolution=org.blindassist.core.SemanticCommandRouter.resolve(text,semanticEngine::classify);
            org.blindassist.core.IntentResult result=resolution.semantic;
            main.post(()->{
                if(!valid(token)||paused||outputSpeaking||job!=semanticGeneration.get())return;
                if(contactConfirmationPending)return;
                if(!resolution.command.isEmpty())listener.onCommand(resolution.command);
                else listener.onFeedback(org.blindassist.core.SpokenText.localize(preferences.getString("language","en"),result.available?"I didn't understand. Please try again.":"Semantic understanding unavailable. Use a fixed command."));
            });
        });
    }
    private void beginEnglishFallback(long token) {
        long now=android.os.SystemClock.elapsedRealtime();
        if(!valid(token)||englishFallback||paused||outputSpeaking||now<outputHoldUntil||now-lastFallback<15000)return;
        diagnostic("Microphone handoff to English fallback",AssistantCommand.Kind.NONE,false);
        englishFallback=true;lastFallback=now;semanticGeneration.incrementAndGet();
        worker.execute(()->{releaseRecording();main.post(()->{
            if(!valid(token)||!englishFallback)return;
            listener.onFeedback("Please repeat your full request after the listening tone.");
            main.postDelayed(new Runnable(){public void run(){
                if(!valid(token)||!englishFallback)return;
                if(outputSpeaking||android.os.SystemClock.elapsedRealtime()<outputHoldUntil){main.postDelayed(this,100);return;}
            englishCapture=new EnglishSemanticCapture(context,new EnglishSemanticCapture.Listener(){
                public void text(String text){finish(text);}
                public void failed(){finish(null);}
                private void finish(String text){
                    if(!valid(token))return;
                    if(englishCapture!=null){englishCapture.close();englishCapture=null;}
                    setActive(false);setActive(true);
                    if(text!=null)semantic(text,generation.get());
                }
            });
            }},300);
        });});
    }
    private void reportFailure(long token) {
        if (!valid(token)||englishFallback) return;
        setActive(false);
        listener.onProblem("Voice activation unavailable. Use Open camera or double tap; enable voice again to retry.");
    }
    private void releaseRecording() {
        microphoneReady=false;
        if(readingService!=null){readingService.shutdown();readingService=null;}
        if (service != null) { service.cancel(); service.shutdown(); service = null; }
        if (recognizer != null) { recognizer.close(); recognizer = null; }
    }
    @Override public void close() {
        if (closed) return;
        closed = true; generation.incrementAndGet();semanticGeneration.incrementAndGet();
        if(englishCapture!=null)englishCapture.close();
        semanticWorker.getQueue().clear();semanticWorker.execute(()->semanticEngine.close());semanticWorker.shutdown();
        preferences.unregisterOnSharedPreferenceChangeListener(languageChanged);
        if(nativeVoice!=null){nativeVoice.close();nativeVoice=null;}
        worker.execute(() -> {
            releaseRecording();
            if (model != null) { model.close(); model = null; }
        });
        worker.shutdown();
    }
}
