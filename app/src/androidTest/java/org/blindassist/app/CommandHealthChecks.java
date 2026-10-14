package org.blindassist.app;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import org.blindassist.app.audio.*;
import org.blindassist.core.*;
import java.lang.reflect.*;

/** End-to-end handler checks. Telephone/service intents are intercepted, never dispatched. */
final class CommandHealthChecks {
    private final Instrumentation i;private MainActivity home;private int passed,failed;
    private final StringBuilder report=new StringBuilder();
    private interface Check{void run()throws Exception;}
    CommandHealthChecks(Instrumentation i){this.i=i;}
    private void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private void ui(Check check)throws Exception{Throwable[] e={null};i.runOnMainSync(()->{try{check.run();}catch(Throwable t){e[0]=t;}});if(e[0]!=null)throw new AssertionError(e[0]);}
    private void waitFor(Check c)throws Exception{Throwable e=null;for(int n=0;n<150;n++){try{c.run();return;}catch(Exception|AssertionError t){e=t;}SystemClock.sleep(100);}throw new AssertionError(e);}
    private void test(String name,Check check){try{check.run();passed++;report.append("PASS ");}catch(Exception|AssertionError e){failed++;report.append("FAIL ").append(e).append(" ");}report.append(name).append('\n'); Bundle progress=new Bundle();progress.putString("stream",name+" completed\n");i.sendStatus(0,progress);}
    private void command(String text)throws Exception{ui(()->{Method m=MainActivity.class.getDeclaredMethod("handleCommand",String.class);m.setAccessible(true);m.invoke(home,text);});}
    private static final class SafeContext extends ContextWrapper {
        Intent call,service;
        SafeContext(Context base){super(base);}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){return super.getSharedPreferences("command-health-isolated",mode);}
        @Override public int checkPermission(String permission,int pid,int uid){return PackageManager.PERMISSION_GRANTED;}
        @Override public void startActivity(Intent intent){call=intent;}
        @Override public ComponentName startForegroundService(Intent intent){service=intent;return new ComponentName(getPackageName(),EmergencyLocationService.class.getName());}
    }
    void run(){
        home=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AppPreferences original=new AppPreferences(home);String language=original.language();float speed=original.speed();
        SharedPreferences settings=home.getSharedPreferences("accessibility",0);boolean muted=settings.getBoolean("muted",false),voice=settings.getBoolean("voiceEnabled",false);
        try{
            ui(()->home.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
            test("Activity resumed before device checks",()->waitFor(()->ui(()->require((Boolean)field(home,"resumed"),"Activity not resumed"))));
            for(CommandGuide.Entry e:CommandGuide.ENTRIES)test("grammar: "+e.command,()->require(VoiceCommandPolicy.available(AssistantCommand.parse(e.command.replace("[phone number]","9876543210")).kind,true),"Unsupported guide command"));
            test("Settings opens",()->{command("open settings");require(((Dialog)field(home,"settingsDialog")).isShowing(),"No Settings");});
            test("SOS opens without sending",()->{command("open s o s");require(((Dialog)field(home,"sosDialog")).isShowing(),"No SOS");});
            test("Back Home closes panels",()->{command("back to home");require(!((Dialog)field(home,"sosDialog")).isShowing()&&!((Dialog)field(home,"settingsDialog")).isShowing(),"Panel remained");});
            for(String name:new String[]{"english","hindi","kannada","marathi","telugu"})test("language: "+name,()->{command("change language to "+name);waitFor(()->require(original.language().equals(AssistantCommand.parse("change language to "+name).value),"Language not stored"));});
            for(String rate:new String[]{"zero point seven five","one","one point two five","one point five","two"})test("speed: "+rate,()->{command("fix to "+rate);waitFor(()->require(original.speed()==Float.parseFloat(AssistantCommand.parse("fix to "+rate).value),"Speed not stored"));});
            command("change language to english");
            test("Auto off",()->{command("auto off");require((Boolean)field(home,"muted"),"Not muted");});
            test("Auto on",()->{command("auto on");require(!(Boolean)field(home,"muted"),"Still muted");});
            test("Camera opens and YOLO produces frames",()->{command("open camera");waitFor(()->ui(()->require((Boolean)field(home,"running")&&(Long)field(home,"lastResult")>0,"No camera inference frames; resumed="+field(home,"resumed")+", status="+field(home,"status")))) ;});
            test("Describe surroundings handler",()->command("describe surroundings"));
            test("Stop detection",()->{command("stop detection");require(!(Boolean)field(home,"running"),"Detection still active");});
            for(String phrase:new String[]{"close","close camera","pause camera"})test("Camera handler: "+phrase,()->{
                command("open camera");
                waitFor(()->ui(()->require((Boolean)field(home,"running"),"Camera not running")));
                command(phrase);
                ui(()->require(!(Boolean)field(home,"running") && !(Boolean)field(home,"pendingStart")
                    && field(home,"analysis")==null && field(home,"boundPreview")==null,"Camera remained bound"));
            });
            test("How to use audio and listening during TTS",()->{
                SpeechOutput speech=(SpeechOutput)field(home,"speech");waitFor(()->require((Boolean)field(speech,"ready"),"Offline voice unavailable"));
                command("how to use");require(speech.isReading(),"Guide not speaking");
                Object microphone=field(home,"voice");require(!(Boolean)field(microphone,"paused"),"Mic paused during speech");
                waitFor(()->require(field(microphone,"readingService")!=null,"No echo-cancelled microphone; resumed="+field(home,"resumed")));
            });
            test("Stop speaking cancels audio",()->{command("stop speaking");require(!((SpeechOutput)field(home,"speech")).isReading(),"Speech queue still active");});
            test("Stop speaking preserves pending SOS work",()->{
                Handler handler=(Handler)field(field(home,"sos"),"main");
                int marker=78419;
                try {
                    ui(()->handler.sendEmptyMessageDelayed(marker,60000));
                    command("stop speaking");
                    ui(()->require(handler.hasMessages(marker),"Speech cancellation cancelled SOS callbacks"));
                } finally { ui(()->handler.removeMessages(marker)); }
            });
            test("Leaving phone input during prompt resumes microphone",()->{
                Object microphone=field(home,"voice");Object stream=field(microphone,"readingService");require(stream!=null,"No microphone");
                Method mode=microphone.getClass().getDeclaredMethod("phoneGrammar",boolean.class,long.class);mode.setAccessible(true);
                long token=((java.util.concurrent.atomic.AtomicLong)field(microphone,"generation")).get();
                ui(()->{mode.invoke(microphone,true,token);((OfflineVoiceActivator)microphone).setOutputSpeaking(true);});
                waitFor(()->require((Boolean)field(stream,"paused"),"Prompt did not suspend phone capture"));
                ui(()->mode.invoke(microphone,false,token));waitFor(()->require(!(Boolean)field(stream,"paused"),"Microphone remained paused"));
                ui(()->((OfflineVoiceActivator)microphone).setOutputSpeaking(false));
            });
            test("Current location opens/fetches",()->{command("current location");Object panel=field(home,"locationFeature");require(((Dialog)field(panel,"dialog")).isShowing(),"No Location panel");});
            test("Current location completes without hanging",()->{
                Object panel=field(home,"locationFeature");for(int n=0;n<400;n++){boolean[] loading={true};ui(()->loading[0]=(Boolean)field(panel,"loading"));if(!loading[0])break;SystemClock.sleep(100);}
                ui(()->{require(!(Boolean)field(panel,"loading"),"Location exceeded deadline");require(((TextView)field(panel,"status")).getText().toString().startsWith("Your current location is "),"Current GPS/address not available");});
            });
            test("My home address display",()->{command("my home address");Object panel=field(home,"locationFeature");require(!((TextView)field(panel,"home")).getText().toString().isEmpty(),"No saved-address feedback");});
            SafeContext safe=new SafeContext(home);safe.getSharedPreferences("",0).edit().clear().commit();AppPreferences isolated=new AppPreferences(safe);
            test("Set home persistence (isolated)",()->{isolated.homeLocation(15.1,74.2,new String[]{"Area","City","District","123456"});AppPreferences reload=new AppPreferences(safe);require(reload.homeLocation()[0]==15.1&&reload.homeAddress()[3].equals("123456"),"Home not persisted");});
            test("Trusted-contact storage (isolated)",()->require(isolated.contact("+15550123456")&&new AppPreferences(safe).contact().equals("+15550123456"),"Contact not persisted"));
            String[] sosMessage={""};SosController[] sos={null};ui(()->sos[0]=new SosController((Context)safe,isolated,message->sosMessage[0]=message));
            try{
                test("SOS Call intent intercepted",()->{ui(()->sos[0].request(false));require(safe.call!=null&&Intent.ACTION_CALL.equals(safe.call.getAction()),"No call intent");});
                test("Emergency uses same call/SMS recipient; service intercepted",()->{
                    safe.call=null;ui(()->sos[0].requestEmergency());require(safe.service!=null&&isolated.contact().equals(safe.service.getStringExtra("recipient")),"Wrong SMS recipient");
                    ResultReceiver receiver=safe.service.getParcelableExtra("receiver");receiver.send(1,new Bundle());waitFor(()->require(safe.call!=null,"No emergency call"));
                    require(safe.call.getData().getSchemeSpecificPart().equals(isolated.contact()),"Wrong call recipient");
                });
                test("SOS location without contact refuses safely",()->{ui(()->{sos[0].cancel();safe.getSharedPreferences("",0).edit().clear().commit();sos[0].request(true);});require(sosMessage[0].startsWith("Save an emergency contact"),"Missing contact not rejected");});
                test("Cancel pending SOS",()->ui(()->sos[0].cancel()));
            }finally{ui(()->sos[0].close());safe.getSharedPreferences("",0).edit().clear().commit();}
            test("Disable voice activation",()->{command("disable voice activation");require(!(Boolean)field(home,"voiceEnabled"),"Voice remains enabled");});
        }catch(Exception|AssertionError e){failed++;report.append("FAIL setup/cleanup ").append(e).append('\n');}
        finally{
            try{
                command("back to home");
                command("change language to "+new String[]{"english","hindi","kannada","marathi","telugu"}[java.util.Arrays.asList(AppPreferences.CODES).indexOf(language)]);command("fix to "+speed);
                ui(()->{((Spinner)field(home,"languagePicker")).setSelection(java.util.Arrays.asList(AppPreferences.CODES).indexOf(language));
                    for(int n=0;n<AppPreferences.RATES.length;n++)if(AppPreferences.RATES[n]==speed)((Spinner)field(home,"speedPicker")).setSelection(n);
                    if((Boolean)field(home,"muted")!=muted)((android.view.View)field(home,"muteButton")).performClick();
                    if((Boolean)field(home,"voiceEnabled")!=voice)((android.view.View)field(home,"voiceButton")).performClick();});
            }catch(Exception|AssertionError e){report.append("RESTORE REQUIRED: ").append(e).append('\n');failed++;}
        }
        report.append("External calls/SMS: intercepted; real delivery NOT tested. GPS fix/address accuracy: not asserted.\n");
        Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");i.finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
