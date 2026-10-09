package org.blindassist.app;
import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.os.*;
import android.widget.TextView;
import org.blindassist.app.audio.*;
import org.blindassist.app.vision.OfflineTextReader;
import org.blindassist.core.*;
import java.lang.reflect.*;
import java.util.concurrent.*;

/** Real TTS/camera controls, rendered OCR fixtures and simulated OCR movement. */
public final class ReadingModeChecks extends Instrumentation {
    private int passed,failed,saved;
    private boolean commandHealth;
    private boolean contactChecks;
    private boolean acousticChecks;
    private boolean parserChecks;
    private boolean nativeChecks,semanticChecks;
    private final StringBuilder report=new StringBuilder();
    private TextReaderActivity activity;
    private MainActivity home;
    private SpeechOutput speech;
    private final String document="The first line has several clearly spoken words.\nThe second line continues in the correct order.\nThe final line finishes this short reading test.";
    private interface Check { void run() throws Exception; }
    private boolean lifecycleChecks;
    private boolean ocrFixtureChecks;
    private boolean coreUpgradeChecks;
    private boolean liveProbe;
    private boolean liveTiming;
    private boolean commandLiveChecks;
    @Override public void onCreate(Bundle args){super.onCreate(args);commandLiveChecks=args!=null&&"true".equals(args.getString("commandLiveChecks"));liveTiming=args!=null&&"true".equals(args.getString("liveTiming"));liveProbe=args!=null&&"true".equals(args.getString("liveProbe"));lifecycleChecks=args!=null&&"true".equals(args.getString("lifecycleChecks"));ocrFixtureChecks=args!=null&&"true".equals(args.getString("ocrFixtureChecks"));coreUpgradeChecks=args!=null&&"true".equals(args.getString("coreUpgradeChecks"));semanticChecks=args!=null&&"true".equals(args.getString("semanticChecks"));nativeChecks=args!=null&&"true".equals(args.getString("nativeChecks"));parserChecks=args!=null&&"true".equals(args.getString("parserChecks"));commandHealth=args!=null&&"true".equals(args.getString("commandHealth"));contactChecks=args!=null&&"true".equals(args.getString("contactChecks"));acousticChecks=args!=null&&"true".equals(args.getString("acousticChecks"));start();}
    private void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private void test(String name,Check check){
        try{check.run();passed++;report.append("PASS ");}catch(Exception|AssertionError e){failed++;report.append("FAIL ").append(e).append(" ");}
        report.append(name).append('\n');
    }
    private void ui(Check check) throws Exception {
        Throwable[] error={null};runOnMainSync(()->{try{check.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private void set(Object o,String name,Object value)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);f.set(o,value);}
    private void waitFor(Check check)throws Exception{
        Throwable last=null;for(int i=0;i<300;i++){try{check.run();return;}catch(Exception|AssertionError e){last=e;}SystemClock.sleep(100);}throw new AssertionError(last);
    }
    private void command(String value)throws Exception{
        ui(()->((OfflineVoiceActivator.Listener)field(field(activity,"voice"),"listener")).onCommand(value));
    }
    private void open()throws Exception{
        if(home==null)home=(MainActivity)startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ActivityMonitor monitor=addMonitor(TextReaderActivity.class.getName(),null,false);
        ui(()->{Method m=MainActivity.class.getDeclaredMethod("openReading");m.setAccessible(true);m.invoke(home);});
        activity=(TextReaderActivity)waitForMonitorWithTimeout(monitor,15000);removeMonitor(monitor);require(activity!=null,"Reader not opened");
        speech=(SpeechOutput)field(activity,"speech");waitFor(()->ui(()->require((Boolean)field(speech,"ready"),"TTS not ready")));
        require(!speech.isReading(),"Reader spoke automatically");
    }
    private void feed(String value)throws Exception{
        ui(()->{((ReadingStability)field(activity,"stability")).accept(value);String stable=((ReadingStability)field(activity,"stability")).accept(value);set(activity,"detectedText",stable);});
    }
    private void pause()throws Exception{
        command("stop reading");saved=speech.readingPosition();
        require(!speech.isReading(),"Stop did not cancel the reading queue");
        long stoppedAt=SystemClock.elapsedRealtime();
        while(speech.isSpeaking() && SystemClock.elapsedRealtime()-stoppedAt<300)SystemClock.sleep(10);
        require(!speech.isSpeaking(),"Audio remained active beyond 300 ms after Stop");
        report.append("Stop acknowledgement ms: ").append(SystemClock.elapsedRealtime()-stoppedAt).append('\n');
        SystemClock.sleep(200);require(saved==speech.readingPosition(),"Position moved while paused");
    }
    private void resume()throws Exception{
        command("start reading");require(speech.isReading(),"Did not resume");require((Integer)field(speech,"partStart")==saved,"Resumed from wrong word");
    }
    private void exit(boolean voice)throws Exception{
        if(voice)command("back to home");else ui(()->activity.findViewById(R.id.readerBack).performClick());
        waitFor(()->require(activity.isFinishing()||activity.isDestroyed(),"Did not exit"));
        waitFor(()->require(home.hasWindowFocus(),"Home not restored"));
        require(field(activity,"imageCapture")==null&&!speech.isReading(),"Reader still running");
        require(speech.readingPosition()==0,"Resume state not cleared");
    }
    private void fixture(String text)throws Exception{
        OfflineTextReader ocr=new OfflineTextReader(getTargetContext());Bitmap b=Bitmap.createBitmap(1200,1600,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);c.drawColor(Color.WHITE);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTextSize(38);
        int y=100;for(String line:text.split("\n")){c.drawText(line,60,y,p);y+=65;}
        CountDownLatch done=new CountDownLatch(1);String[] result={""};Exception[] error={null};
        ocr.process(b,0,"en",(value,e)->{result[0]=value;error[0]=e;done.countDown();});
        require(done.await(40,TimeUnit.SECONDS),"OCR timed out");b.recycle();ocr.close();
        require(error[0]==null&&result[0].replaceAll("\\s+"," ").equals(text.replaceAll("\\s+"," ")),"OCR start/order/end mismatch: error="+error[0]+" text="+result[0]);
    }
    private void deliverLive(String value,Exception error)throws Exception{
        ui(()->{Method m=TextReaderActivity.class.getDeclaredMethod("acceptLiveText",String.class,Exception.class);m.setAccessible(true);m.invoke(activity,value,error);});
    }
    private void runCommandLiveChecks(){
        try{
            open();waitFor(()->require(field(activity,"imageCapture")!=null,"Camera not ready"));
            // Isolate completion/state tests from physical image content. Capture
            // remains separately exercised by liveProbe and OCR fixture checks.
            ui(()->set(activity,"busy",true));
            test("No OCR or speech before Start",()->{require(!(Boolean)field(activity,"readWhenReady")&&!speech.isReading(),"Unrequested read");require((Long)field(activity,"busyRequest")==0,"Unrequested capture");});
            test("One nonempty result reaches TTS without agreement",()->{command("start reading");require((Boolean)field(activity,"readWhenReady"),"No request");deliverLive(document,null);waitFor(()->require(speech.isReading()&&speech.readingPosition()>0,"No TTS range"));require(!((ReadingStability)field(activity,"stability")).verified(),"Test accidentally used consensus");});
            test("Stop preserves position and Start resumes without capture",()->{pause();long request=(Long)field(activity,"busyRequest");resume();require(!(Boolean)field(activity,"readWhenReady")&&(Long)field(activity,"busyRequest")==request,"Resume recaptured");pause();});
            test("Late result after Stop cannot replace document",()->{String before=speech.readingText();deliverLive("Unrequested replacement",null);require(before.equals(speech.readingText()),"Late overwrite");});
            test("Empty OCR releases request and permits retry",()->{ui(()->{speech.stop();set(activity,"detectedText","");});command("start reading");deliverLive("",null);require(!(Boolean)field(activity,"readWhenReady")&&!speech.isReading(),"Empty result stuck/spoken");command("start reading");require((Boolean)field(activity,"readWhenReady"),"Retry unavailable");});
            test("Unusable frame releases request; usable retry speaks",()->{deliverLive("",new OfflineTextReader.QualityException("Hold the phone steady."));require(!(Boolean)field(activity,"readWhenReady"),"Quality failure stuck");command("start reading");deliverLive(document,null);waitFor(()->require(speech.isReading(),"Usable retry blocked"));pause();});
            test("Stop before OCR completion prevents auto-read",()->{ui(()->{speech.stop();set(activity,"detectedText","");});command("start reading");command("stop reading");deliverLive(document,null);require(!speech.isReading()&&((String)field(activity,"detectedText")).isEmpty(),"Stopped request spoke");});
            test("Snapshot source rejects late live text",()->{ui(()->{Class<?> c=field(activity,"source").getClass();set(activity,"source",Enum.valueOf((Class)c,"SNAPSHOT"));set(activity,"detectedText",document);speech.restoreReading(document,0);set(activity,"readWhenReady",true);});deliverLive("Wrong live source",null);require(document.equals(field(activity,"detectedText")),"Snapshot overwritten");command("stop reading");});
            test("Existing Reading command returns Snapshot to Live",()->{command("open reading mode");require(field(activity,"source").toString().equals("LIVE_VIDEO"),"Still snapshot");require(speech.readingText().isEmpty()&&((String)field(activity,"detectedText")).isEmpty(),"Snapshot source retained");command("start reading");require((Boolean)field(activity,"readWhenReady"),"Live not requested");deliverLive(document,null);waitFor(()->require(speech.isReading(),"Live did not restart"));pause();});
            ui(()->set(activity,"busy",false));exit(true);
        }catch(Exception|AssertionError e){failed++;report.append("FAIL setup/cleanup ").append(e).append('\n');}
        Bundle result=new Bundle();result.putString("stream",report+"Passed="+passed+" Failed="+failed+"\n");finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
    private boolean getArgumentsForTiming(){
        if(!liveTiming)return false;
        try{
            open();long began=SystemClock.elapsedRealtime();command("start reading");
            String last="";
            for(int attempt=0;attempt<25;attempt++){
                SystemClock.sleep(1000);
                java.util.List<String> frames=new java.util.ArrayList<>();
                ui(()->frames.addAll((java.util.Collection<String>)field(field(activity,"stability"),"recent")));
                if(frames.size()>1){String next=frames.get(frames.size()-1),previous=frames.get(frames.size()-2);
                    if(!next.equals(last)){
                        last=next;
                        Method normalize=ReadingStability.class.getDeclaredMethod("agreementKey",String.class);normalize.setAccessible(true);
                        String a=(String)normalize.invoke(null,previous),b=(String)normalize.invoke(null,next);
                        Method near=ReadingStability.class.getDeclaredMethod("near",String.class,String.class,int.class);near.setAccessible(true);
                        int low=0,high=Math.max(a.length(),b.length());
                        while(low<high){int mid=(low+high)/2;if((Boolean)near.invoke(null,a,b,mid))high=mid;else low=mid+1;}
                        String[] al=previous.split("\\n+"),bl=next.split("\\n+");int raw=0,normalized=0,similar=0;
                        for(String line:bl){for(String old:al)if(ReadingStability.key(line).equals(ReadingStability.key(old))){raw++;break;}
                            for(String old:al)if(normalize.invoke(null,line).equals(normalize.invoke(null,old))){normalized++;break;} for(String old:al){String x=(String)normalize.invoke(null,line),y=(String)normalize.invoke(null,old);if(x.length()>=20&&(Boolean)near.invoke(null,x,y,Math.max(1,Math.max(x.length(),y.length())/25))){similar++;break;}}}
                        report.append("elapsedMs=").append(SystemClock.elapsedRealtime()-began).append(" chars=").append(next.length())
                            .append(" editDistance=").append(low).append(" limit=").append(Math.max(a.length(),b.length())/25)
                            .append(" lines=").append(al.length).append('/').append(bl.length).append(" exactLines=").append(raw)
                            .append(" similarLines=").append(similar).append(" samePage=").append(ReadingPosition.samePage(previous,next)).append(" normalizedLines=").append(normalized).append('\n');
                    }
                }
                if(speech.isReading()&&speech.readingPosition()>0){report.append("TTS range reached ms=").append(SystemClock.elapsedRealtime()-began).append('\n');break;}
            }
            require(speech.isReading()&&speech.readingPosition()>0,"No live TTS within probe");
            pause();resume();pause();
        }catch(Exception|AssertionError e){report.append("FAIL ").append(e).append('\n');}
        Bundle result=new Bundle();result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return true;
    }
    @Override public void onStart(){
        if(commandLiveChecks){runCommandLiveChecks();return;}
        if(getArgumentsForTiming()) { return; }
        if(liveProbe){
            try{
                open();long liveBegan=SystemClock.elapsedRealtime();command("start reading");waitFor(()->require(speech.isReading()&&speech.readingPosition()>0,"Live one-shot did not speak"));report.append("Live command-to-TTS-range ms=").append(SystemClock.elapsedRealtime()-liveBegan).append('\n');
                ui(()->report.append("Live chars=").append(((String)field(activity,"detectedText")).length()).append(" status=").append(((TextView)field(activity,"status")).getText()).append('\n'));
                require(!((String)field(activity,"detectedText")).isEmpty(),"Live camera did not reach ready");
                command("start reading");waitFor(()->require(speech.isReading()&&speech.readingPosition()>0,"Live text did not reach TTS range callback"));
                command("stop reading");int liveOffset=speech.readingPosition();String liveDocument=speech.readingText();
                require(!speech.isReading(),"Live stop failed");command("start reading");
                require(speech.isReading()&&speech.readingPosition()>=liveOffset&&speech.readingText().equals(liveDocument),"Live resume lost source/position");
                command("stop reading");report.append("Live TTS range, stop and resume verified; offset=").append(liveOffset).append('\n');
                ui(()->activity.findViewById(R.id.readerCapture).performClick());SystemClock.sleep(12000);
                ui(()->report.append("Snapshot chars=").append(((String)field(activity,"detectedText")).length()).append(" status=").append(((TextView)field(activity,"status")).getText()).append('\n'));
                require(!speech.isReading(),"Snapshot automatically started document speech");
                require(speech.readingPosition()==0,"New snapshot did not reset position");
                require(speech.readingText().equals(field(activity,"detectedText")),"Snapshot source not stored");
                require(!speech.readingText().isEmpty(),"Snapshot empty");
                ui(()->require(((TextView)field(activity,"status")).getText().toString().equals("Snapshot ready. Say start reading."),"Snapshot not ready"));
                command("start reading");SystemClock.sleep(1500);report.append("Reading active=").append(speech.isReading()).append('\n');
                command("stop reading");report.append("Stopped=").append(!speech.isReading()).append(" offset=").append(speech.readingPosition()).append('\n');
            }catch(Exception|AssertionError e){report.append("Probe error=").append(e).append('\n');}
            Bundle result=new Bundle();result.putString("stream",report.toString());finish(Activity.RESULT_OK,result);return;
        }
        if(lifecycleChecks){
            AppPreferences prefs=new AppPreferences(getTargetContext());String language=prefs.language();prefs.language("en");
            test("Camera produces fresh observations",()->{home=(MainActivity)startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));ui(()->{Method m=MainActivity.class.getDeclaredMethod("handleCommand",String.class);m.setAccessible(true);m.invoke(home,"open camera");});waitFor(()->require((Boolean)field(home,"running")&&(Long)field(home,"lastResult")>0,"No fresh Camera results"));});
            test("Reader stops Object Detection",()->{open();require(!(Boolean)field(home,"running"),"Camera overlap");});
            test("Paused text survives Activity recreation",()->{feed(document);command("start reading");waitFor(()->require(speech.readingPosition()>0,"No TTS range"));pause();String original=speech.readingText();int offset=speech.readingPosition();ActivityMonitor monitor=addMonitor(TextReaderActivity.class.getName(),null,false);ui(()->activity.recreate());TextReaderActivity next=(TextReaderActivity)waitForMonitorWithTimeout(monitor,15000);removeMonitor(monitor);require(next!=null,"No recreated reader");activity=next;speech=(SpeechOutput)field(activity,"speech");waitFor(()->require((Boolean)field(speech,"ready"),"TTS unavailable"));require(speech.readingPosition()==offset&&speech.readingText().equals(original),"Lost document position");require(!speech.isReading(),"Auto-resumed after recreation");saved=offset;resume();pause();});
            test("Reader background cancels analysis",()->{ui(()->home.startActivity(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));waitFor(()->require(!(Boolean)field(activity,"active"),"Reader not stopped"));require(field(activity,"imageCapture")==null&&!speech.isReading(),"Reader processing continued");});
            test("Camera stop clears perception",()->{ui(()->{Method m=MainActivity.class.getDeclaredMethod("handleCommand",String.class);m.setAccessible(true);m.invoke(home,"close");});require(!(Boolean)field(home,"running")&&field(home,"sceneQuality")==null,"Stale perception after stop");});
            prefs.language(language);Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);return;
        }
        if(ocrFixtureChecks){
            test("paragraph OCR",()->fixture("A reader needs complete sentences.\nEvery word follows the previous word.\nThis sentence is the final sentence."));
            test("book-page OCR",()->fixture("Chapter One\nMorning light filled the room.\nAn open book lay on the table.\nShe read every line on the page.\nThis is the final line."));
            Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);return;
        }
        if(coreUpgradeChecks){new CoreUpgradeChecks(this).run();return;}
        if(semanticChecks){new SemanticChecks(this).run();return;}
        if(nativeChecks){new NativeLanguageChecks(this).run();return;}
        if(parserChecks) {
            for(String language:new String[]{"hi","kn","mr","te"})
                for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet())
                    test("Android parser: "+language+" "+entry.getValue(),()->{
                        String suffix=entry.getValue().equals("set emergency number")?" +919876543210":"";
                        AssistantCommand actual=AssistantCommand.parse("\u00a0"+entry.getKey()+suffix+"\t");
                        AssistantCommand expected=AssistantCommand.parse(entry.getValue()+suffix);
                        require(actual.kind==expected.kind&&actual.value.equals(expected.value),"Mapping mismatch");
                    });
            test("Android English whitespace",()->require(AssistantCommand.parse("\t open\u00a0camera \n").kind==AssistantCommand.Kind.CAMERA,"Whitespace mismatch"));
            Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");
            finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);return;
        }
        if(acousticChecks){new AcousticCommandChecks(this).run();return;}
        if(contactChecks){new ContactChecks(this).run();return;}
        if(commandHealth){new CommandHealthChecks(this).run();return;}
        AppPreferences prefs=new AppPreferences(getTargetContext());String savedLanguage=prefs.language();float savedSpeed=prefs.speed();prefs.language("en");prefs.speed(1f);
        test("1 open Reading Mode silently",()->open());
        test("2 live Start uses first available OCR",()->{feed(document);command("start reading");require(speech.isReading(),"Live Start failed");});
        test("3 live Stop during first line",()->{waitFor(()->require(speech.readingPosition()>0,"No word progress callback"));pause();require(saved<document.indexOf('\n'),"Missed first line");});
        test("4 live resume at saved word",()->{String original=speech.readingText();ui(()->speech.prepareReading("Different camera text must not replace a paused document."));require(speech.readingText().equals(original)&&speech.readingPosition()==saved,"Camera replaced paused source");resume();});
        test("5 live Stop midway through lines",()->{waitFor(()->require(speech.readingPosition()>document.indexOf('\n')+5,"No second-line progress"));pause();});
        test("6 live resumes correct second-line position",()->resume());
        test("7 snapshot Start",()->{
            pause();waitFor(()->require(field(activity,"imageCapture")!=null,"No camera"));ui(()->activity.findViewById(R.id.readerCapture).performClick());
            waitFor(()->require(field(activity,"source").toString().equals("SNAPSHOT")&&!(Boolean)field(activity,"busy"),"Snapshot incomplete"));
            // Use a known OCR document to isolate speech from whatever the physical camera sees.
            ui(()->set(activity,"detectedText",document));command("start reading");require(speech.isReading(),"Snapshot Start failed");
        });
        test("8 snapshot Stop midway",()->{waitFor(()->require(speech.readingPosition()>5,"No snapshot progress"));pause();});
        test("9 snapshot resume",()->resume());
        test("10 repeated Stop Start cycles",()->{for(int i=0;i<3;i++){pause();resume();}pause();});
        test("11 full paragraph OCR",()->fixture("A reader needs complete sentences.\nEvery word follows the previous word.\nThis sentence is the final sentence."));
        test("12 multiline book-page OCR",()->fixture("Chapter One\nMorning light filled the room.\nAn open book lay on the table.\nShe read every line on the page.\nThis is the final line."));
        test("13 slight live OCR movement preserves text",()->{
            ReadingStability s=new ReadingStability();require(s.accept(document).isEmpty(),"Unverified first result accepted");require(s.accept(document).equals(document),"Stable result unavailable");
            require(s.accept(document.substring(4)).equals(document),"Transient movement replaced stable text");
        });
        test("14 duplicate OCR frames do not append",()->{ReadingStability s=new ReadingStability();s.accept(document);for(int i=0;i<15;i++)require(s.accept(document).equals(document),"Duplicated document");});
        test("15 document ends without restarting",()->{
            resume();waitFor(()->require(!speech.isReading(),"Document did not end"));int end=speech.readingPosition();
            command("start reading");require(!speech.isReading()&&speech.readingPosition()==end,"Replayed completed document");
        });
        test("16 Back to Home while reading",()->{
            ui(()->{speech.stop();set(activity,"detectedText",document);});command("start reading");
            require(((TextView)activity.findViewById(R.id.readerBack)).getText().toString().equals("Back to Home"),"Wrong button label");exit(true);
        });
        test("17 Back to Home while paused",()->{open();feed(document);command("start reading");pause();exit(false);});
        test("18 Cancel interrupts reading",()->{open();feed(document);command("start reading");command("cancel");require(!speech.isReading(),"Cancel was ignored during speech");});
        test("19 Paused reading suppresses alignment speech",()->{command("stop reading");ui(()->{Method m=TextReaderActivity.class.getDeclaredMethod("guide",String.class);m.setAccessible(true);m.invoke(activity,"Hold the phone steady.");});require(!speech.isSpeaking(),"Guidance restarted speech after Stop");});
        test("20 Empty snapshot does not wait forever",()->{ui(()->{speech.stop();set(activity,"source",Enum.valueOf((Class)field(activity,"source").getClass(),"SNAPSHOT"));set(activity,"snapshotRequested",false);set(activity,"detectedText","");});command("start reading");require(!(Boolean)field(activity,"readWhenReady"),"Empty snapshot waits for nonexistent live OCR");exit(false);});
        prefs.language(savedLanguage);prefs.speed(savedSpeed);
        Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
