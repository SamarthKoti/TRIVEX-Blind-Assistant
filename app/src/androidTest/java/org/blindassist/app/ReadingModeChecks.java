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
    private boolean nativeChecks;
    private final StringBuilder report=new StringBuilder();
    private TextReaderActivity activity;
    private MainActivity home;
    private SpeechOutput speech;
    private final String document="The first line has several clearly spoken words.\nThe second line continues in the correct order.\nThe final line finishes this short reading test.";
    private interface Check { void run() throws Exception; }
    @Override public void onCreate(Bundle args){super.onCreate(args);nativeChecks=args!=null&&"true".equals(args.getString("nativeChecks"));parserChecks=args!=null&&"true".equals(args.getString("parserChecks"));commandHealth=args!=null&&"true".equals(args.getString("commandHealth"));contactChecks=args!=null&&"true".equals(args.getString("contactChecks"));acousticChecks=args!=null&&"true".equals(args.getString("acousticChecks"));start();}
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
        ui(()->{String stable=((ReadingStability)field(activity,"stability")).accept(value);set(activity,"detectedText",stable);});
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
        require(error[0]==null&&result[0].replaceAll("\\s+"," ").equals(text.replaceAll("\\s+"," ")),"OCR start/order/end mismatch");
    }
    @Override public void onStart(){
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
        test("4 live resume at saved word",()->resume());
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
            ReadingStability s=new ReadingStability();require(s.accept(document).equals(document),"First result unavailable");
            require(s.accept(document.substring(4)).equals(document),"Transient movement replaced stable text");
        });
        test("14 duplicate OCR frames do not append",()->{ReadingStability s=new ReadingStability();for(int i=0;i<15;i++)require(s.accept(document).equals(document),"Duplicated document");});
        test("15 document ends without restarting",()->{
            resume();waitFor(()->require(!speech.isReading(),"Document did not end"));int end=speech.readingPosition();
            command("start reading");require(!speech.isReading()&&speech.readingPosition()==end,"Replayed completed document");
        });
        test("16 Back to Home while reading",()->{
            ui(()->{speech.stop();set(activity,"detectedText",document);});command("start reading");
            require(((TextView)activity.findViewById(R.id.readerBack)).getText().toString().equals("Back to Home"),"Wrong button label");exit(true);
        });
        test("17 Back to Home while paused",()->{open();feed(document);command("start reading");pause();exit(false);});
        prefs.language(savedLanguage);prefs.speed(savedSpeed);
        Bundle result=new Bundle();result.putString("stream",report+"Passed: "+passed+" Failed: "+failed+"\n");finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
