package org.blindassist.app.audio;

import android.media.*;
import android.media.audiofx.*;
import android.os.*;
import org.vosk.Recognizer;
import org.vosk.android.RecognitionListener;

/** Full-duplex microphone capture for reading and realtime camera controls. */
final class ReadingVoiceStream {
    private final Recognizer recognizer;
    private final AudioRecord recorder;
    private final Handler main=new Handler(Looper.getMainLooper());
    private AcousticEchoCanceler echo;
    private NoiseSuppressor noise;
    private volatile boolean running,paused,reset;
    private final java.util.concurrent.atomic.AtomicReference<String> nextGrammar=new java.util.concurrent.atomic.AtomicReference<>();
    private Thread thread;
    ReadingVoiceStream(android.content.Context context,Recognizer recognizer) {
        if(androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new SecurityException("Microphone permission missing");
        this.recognizer=recognizer;
        int size=Math.max(3200,AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT));
        recorder=new AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION,16000,
            AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,size);
        if(recorder.getState()!=AudioRecord.STATE_INITIALIZED){recorder.release();throw new IllegalStateException("Reading microphone unavailable");}
        try {
            if(AcousticEchoCanceler.isAvailable()){echo=AcousticEchoCanceler.create(recorder.getAudioSessionId());if(echo!=null)echo.setEnabled(true);}
            if(NoiseSuppressor.isAvailable()){noise=NoiseSuppressor.create(recorder.getAudioSessionId());if(noise!=null)noise.setEnabled(true);}
        } catch(RuntimeException ignored) { /* Device preprocessing is optional. */ }
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReadingVoice","Echo cancellation enabled: "+(echo!=null&&echo.getEnabled()));
    }
    void startListening(RecognitionListener listener) {
        startListening(listener,()->{});
    }
    void startListening(RecognitionListener listener,Runnable ready) {
        running=true;
        thread=new Thread(()->{
            try {
                recorder.startRecording();
                if(recorder.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Reading microphone did not start");
                main.post(()->{if(running)ready.run();});
                short[] buffer=new short[320];long lastPartial=0;
                while(running) {
                    int count=recorder.read(buffer,0,buffer.length);
                    if(!running)break;
                    if(count<0)throw new IllegalStateException("Reading microphone error");
                    String grammar=nextGrammar.getAndSet(null);
                    if(grammar!=null){recognizer.reset();recognizer.setGrammar(grammar);recognizer.setEndpointerMode(phoneInput?0:1);}
                    if(reset){recognizer.reset();reset=false;}
                    if(paused||count==0)continue;
                    if(recognizer.acceptWaveForm(buffer,count)) {
                        String result=recognizer.getResult();main.post(()->{if(running)listener.onResult(result);});
                    } else if(SystemClock.elapsedRealtime()-lastPartial>=100) {
                        lastPartial=SystemClock.elapsedRealtime();String result=recognizer.getPartialResult();
                        main.post(()->{if(running)listener.onPartialResult(result);});
                    }
                }
            } catch(Exception error){if(running)main.post(()->{if(running)listener.onError(error);});}
        },"reading-voice");thread.start();
    }
    void setPause(boolean value){if(paused==value)return;paused=value;if(!value)reset=true;}
    void reset(){reset=true;}
    private volatile boolean phoneInput;
    void setGrammar(String grammar,boolean phone){phoneInput=phone;nextGrammar.set(grammar);}
    void shutdown(){
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexVoice","Microphone not_ready stream_shutdown");
        running=false;try{recorder.stop();}catch(IllegalStateException ignored){}
        if(thread!=null)try{thread.join();}catch(InterruptedException e){Thread.currentThread().interrupt();}
        if(echo!=null)echo.release();if(noise!=null)noise.release();recorder.release();
    }
}
