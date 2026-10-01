package org.blindassist.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.tts.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import org.vosk.*;
import org.vosk.android.StorageService;
import org.blindassist.core.*;

/** Synthetic offline speech through the actual bundled Vosk model; no actions/calls/SMS. */
final class AcousticCommandChecks {
    private final Instrumentation i;
    AcousticCommandChecks(Instrumentation i){this.i=i;}
    private Object field(Object target,String name)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    void run(){
        StringBuilder report=new StringBuilder();int passed=0,failed=0;TextToSpeech[] tts={null};Model model=null;
        android.content.SharedPreferences settings=i.getTargetContext().getSharedPreferences("accessibility",0);boolean originalVoice=settings.getBoolean("voiceEnabled",false);
        try {
            MainActivity activity=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            i.runOnMainSync(()->{activity.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);try{if(!(Boolean)field(activity,"voiceEnabled"))((android.view.View)field(activity,"voiceButton")).performClick();}catch(Exception e){throw new RuntimeException(e);}});
            Object voice=field(activity,"voice");String grammar=null;
            for(int n=0;n<200;n++){grammar=(String)field(voice,"commandGrammar");if(grammar!=null)break;SystemClock.sleep(100);}
            if(grammar==null)throw new IllegalStateException("Voice grammar not ready");
            CountDownLatch ready=new CountDownLatch(1);int[] status={-1};
            i.runOnMainSync(()->tts[0]=new TextToSpeech(i.getTargetContext(),s->{status[0]=s;ready.countDown();}));
            if(!ready.await(20,TimeUnit.SECONDS)||status[0]!=TextToSpeech.SUCCESS)throw new IllegalStateException("TTS not ready");
            List<Voice> voices=new ArrayList<>();for(Voice v:tts[0].getVoices())if(!v.isNetworkConnectionRequired()&&v.getLocale().getLanguage().equals("en"))voices.add(v);
            voices.sort(Comparator.comparing(v->!v.getLocale().getCountry().equals("IN")));
            if(voices.isEmpty())throw new IllegalStateException("No offline English voice");tts[0].setVoice(voices.get(0));tts[0].setSpeechRate(1f);
            model=new Model(StorageService.sync(i.getTargetContext(),"voice-model","voice"));
            String[] phrases={"open settings","back to home","open camera","start camera","close","pause camera","stop detection","open reading mode","start reading","stop reading","take snapshot","click photo","open s o s","add phone number","change phone number","save contact","open location","current location","set home location","my home address","auto on","auto off","how to use","fix to one point five","fix to one","change language to hindi","emergency","s o s call","s o s location","cancel"};
            for(String phrase:phrases){
                File file=new File(i.getTargetContext().getCacheDir(),"command-check.wav");CountDownLatch done=new CountDownLatch(1);boolean[] error={false};
                tts[0].setOnUtteranceProgressListener(new UtteranceProgressListener(){public void onStart(String id){}public void onDone(String id){done.countDown();}public void onError(String id){error[0]=true;done.countDown();}});
                if(tts[0].synthesizeToFile(phrase,new Bundle(),file,"check")!=TextToSpeech.SUCCESS||!done.await(15,TimeUnit.SECONDS)||error[0])throw new IllegalStateException("Synthesis failed");
                byte[] wav=Files.readAllBytes(file.toPath());ByteBuffer b=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);int rate=0,offset=0,length=0;
                for(int p=12;p+8<=wav.length;){int len=b.getInt(p+4);String tag=new String(wav,p,4,java.nio.charset.StandardCharsets.US_ASCII);if(tag.equals("fmt ")){rate=b.getInt(p+12);if(b.getShort(p+10)!=1||b.getShort(p+22)!=16)throw new IllegalStateException("Unexpected PCM format");}if(tag.equals("data")){offset=p+8;length=Math.min(len,wav.length-offset);break;}p+=8+len+(len&1);}
                if(rate==0||length==0)throw new IllegalStateException("No PCM");
                AssistantCommand expected=AssistantCommand.parse(phrase);
                for(int mode=0;mode<=1;mode++)try(Recognizer r=new Recognizer(model,rate,grammar)){
                    r.setWords(true);r.setEndpointerMode(mode);boolean matched=false;double delay=-1;int chunk=rate/50*2;
                    byte[] pcm=new byte[length+rate*2*3];System.arraycopy(wav,offset,pcm,0,length);
                    for(int p=0;p<pcm.length;p+=chunk){byte[] packet=Arrays.copyOfRange(pcm,p,Math.min(p+chunk,pcm.length));if(!r.acceptWaveForm(packet,packet.length))continue;
                        JSONObject result=new JSONObject(r.getResult());AssistantCommand actual=AssistantCommand.parse(result.optString("text"));JSONArray words=result.optJSONArray("result");double min=1,avg=0,end=0;
                        if(words==null||words.length()==0)continue;for(int n=0;n<words.length();n++){JSONObject w=words.getJSONObject(n);double c=w.optDouble("conf");min=Math.min(min,c);avg+=c;end=Math.max(end,w.optDouble("end"));}avg/=words.length();
                        if(actual.kind==expected.kind&&actual.value.equals(expected.value)&&VoiceCommandPolicy.confidence(actual.kind,min,avg)){matched=true;delay=(p+packet.length)/(rate*2.0)-end;break;}
                    }
                    if(matched)passed++;else failed++;report.append(matched?"PASS ":"FAIL ").append(phrase).append(" mode=").append(mode).append(" endpoint_ms=").append(Math.round(delay*1000)).append('\n');
                }
                file.delete();Bundle progress=new Bundle();progress.putString("stream","Acoustic check completed: "+phrase+"\n");i.sendStatus(0,progress);
            }
        }catch(Exception e){failed++;report.append("ERROR ").append(e.getClass().getSimpleName()).append(": ").append(e.getMessage()).append('\n');}
        finally{if(model!=null)model.close();if(tts[0]!=null)tts[0].shutdown();settings.edit().putBoolean("voiceEnabled",originalVoice).commit();}
        report.append("Synthetic audio only; live microphone/accent/noise performance requires user testing.\nPassed: ").append(passed).append(" Failed: ").append(failed).append('\n');Bundle result=new Bundle();result.putString("stream",report.toString());i.finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
