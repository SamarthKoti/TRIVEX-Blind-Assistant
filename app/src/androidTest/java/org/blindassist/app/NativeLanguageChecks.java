package org.blindassist.app;
import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import java.util.concurrent.*;

/** Capability probes only: does not send commands, contact data, or microphone audio. */
final class NativeLanguageChecks {
    private final Instrumentation instrumentation;
    NativeLanguageChecks(Instrumentation value){instrumentation=value;}
    void run() {
        StringBuilder report=new StringBuilder();
        for(String language:new String[]{"hi","kn","mr","te"}) {
            CountDownLatch done=new CountDownLatch(1);
            SpeechRecognizer[] recognizer={null};String[] status={"timeout"};
            instrumentation.runOnMainSync(()->{
                if(!SpeechRecognizer.isRecognitionAvailable(instrumentation.getTargetContext())){status[0]="service unavailable";done.countDown();return;}
                recognizer[0]=SpeechRecognizer.createSpeechRecognizer(instrumentation.getTargetContext());
                Intent intent=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE,language+"-IN").putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                if(Build.VERSION.SDK_INT<33){status[0]="capability query requires Android 13";done.countDown();return;}
                recognizer[0].checkRecognitionSupport(intent,instrumentation.getTargetContext().getMainExecutor(),new RecognitionSupportCallback(){
                    public void onSupportResult(RecognitionSupport support){status[0]="online="+match(support.getOnlineLanguages(),language)+", installed="+match(support.getInstalledOnDeviceLanguages(),language);done.countDown();}
                    public void onError(int error){status[0]="capability error="+error;done.countDown();}
                });
            });
            try{done.await(8,TimeUnit.SECONDS);}catch(InterruptedException error){Thread.currentThread().interrupt();}
            instrumentation.runOnMainSync(()->{if(recognizer[0]!=null)recognizer[0].destroy();});
            report.append(language).append(": ").append(status[0]).append('\n');
        }
        Bundle result=new Bundle();result.putString("stream",report+"Capability query only; live recognition still needs spoken testing.\n");instrumentation.finish(Activity.RESULT_OK,result);
    }
    private static boolean match(java.util.List<String> values,String language){for(String value:values)if(value.equals(language)||value.startsWith(language+"-"))return true;return false;}
}
