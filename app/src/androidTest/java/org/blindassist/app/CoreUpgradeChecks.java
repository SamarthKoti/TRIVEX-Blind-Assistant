package org.blindassist.app;
import android.app.*;import android.os.*;import android.graphics.*;import java.util.concurrent.*;import org.blindassist.app.vision.*;import org.blindassist.core.*;
/** Real bundled Tesseract models, synthetic printed fixtures; no speech commands or contacts. */
final class CoreUpgradeChecks {
 private final Instrumentation test;private int passed,failed;private final StringBuilder report=new StringBuilder();
 CoreUpgradeChecks(Instrumentation test){this.test=test;}
 private void fixture(String code,String line)throws Exception{
  Bitmap image=Bitmap.createBitmap(1200,900,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(image);canvas.drawColor(Color.WHITE);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTextSize(48);if(!"en".equals(code))canvas.drawText("English heading",55,65,paint);for(int i=0;i<5;i++)canvas.drawText(line,55,140+i*120,paint);
  OfflineTextReader reader=new OfflineTextReader(test.getTargetContext());CountDownLatch latch=new CountDownLatch(1);String[] text={""};Exception[] error={null};long started=SystemClock.elapsedRealtime();
  reader.process(image,0,code,true,(value,e)->{text[0]=value;error[0]=e;latch.countDown();});
  boolean done=latch.await(45,TimeUnit.SECONDS);if(!done)reader.cancel();reader.close();if(done)image.recycle();
  if(!done||error[0]!=null||text[0].isEmpty())throw new AssertionError("OCR "+code+" "+error[0]);
  if("en".equals(code)&&!text[0].contains("patient care"))throw new AssertionError("English words missing");
  if(!"en".equals(code)){if(!text[0].toLowerCase(java.util.Locale.ROOT).contains("english"))throw new AssertionError("Mixed English missing");int lo="kn".equals(code)?0x0C80:"te".equals(code)?0x0C00:0x0900;long letters=text[0].codePoints().filter(c->c>=lo&&c<lo+128).count();if(letters<4)throw new AssertionError("Selected script missing");}
  report.append(code).append(" model OCR ms=").append(SystemClock.elapsedRealtime()-started).append(" output=").append(text[0].replace('\n',' ')).append('\n');
 }
 private void exposureChange()throws Exception{
  OfflineTextReader reader=new OfflineTextReader(test.getTargetContext());
  try{for(int background:new int[]{255,215}){
   Bitmap image=Bitmap.createBitmap(1000,700,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(image);canvas.drawColor(Color.rgb(background,background,background));Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTextSize(48);for(int i=0;i<4;i++)canvas.drawText("Reading survives exposure changes.",35,100+i*120,paint);
   CountDownLatch done=new CountDownLatch(1);Exception[] error={null};String[] value={""};reader.process(image,0,"en",(s,e)->{value[0]=s;error[0]=e;done.countDown();});boolean completed=done.await(20,TimeUnit.SECONDS);if(completed)image.recycle();
   if(!completed||error[0]!=null||!value[0].contains("exposure"))throw new AssertionError("Exposure change blocked OCR: "+error[0]);
  }}finally{reader.close();}report.append("Exposure change: both readable frames processed\n");
 }
 private void sidewaysText()throws Exception{
  Bitmap upright=Bitmap.createBitmap(1000,700,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(upright);c.drawColor(Color.WHITE);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(Color.BLACK);p.setTextSize(48);for(int i=0;i<4;i++)c.drawText("Modern healthcare improves patient care.",30,100+i*120,p);
  Matrix matrix=new Matrix();matrix.postRotate(90);Bitmap sideways=Bitmap.createBitmap(upright,0,0,1000,700,matrix,true);upright.recycle();
  OfflineTextReader reader=new OfflineTextReader(test.getTargetContext());CountDownLatch done=new CountDownLatch(1);Exception[] error={null};String[] value={""};reader.process(sideways,0,"en",true,(s,e)->{value[0]=s;error[0]=e;done.countDown();});boolean completed=done.await(30,TimeUnit.SECONDS);reader.close();if(completed)sideways.recycle();
  if(!completed||error[0]!=null||!value[0].contains("patient care"))throw new AssertionError("Sideways text failed: "+error[0]+" output="+value[0]);report.append("Sideways text recovered in reading order\n");
 }
 private void brokenModel()throws Exception{
  java.io.File base=new java.io.File(test.getTargetContext().getCacheDir(),"ocr-invalid-test");java.io.File data=new java.io.File(base,"ocr/tessdata");if(!data.mkdirs()&&!data.isDirectory())throw new AssertionError("test directory");java.io.File file=new java.io.File(data,"eng.traineddata");try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){out.write(new byte[120001]);}
  android.content.Context context=new android.content.ContextWrapper(test.getTargetContext()){public android.content.Context getApplicationContext(){return this;}public java.io.File getFilesDir(){return base;}};
  Bitmap image=Bitmap.createBitmap(800,600,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(image);c.drawColor(Color.WHITE);Paint p=new Paint();p.setColor(Color.BLACK);p.setTextSize(48);for(int i=0;i<5;i++)c.drawText("Readable sample words",30,80+i*90,p);
  OfflineTextReader reader=new OfflineTextReader(context);CountDownLatch done=new CountDownLatch(1);Exception[] error={null};reader.process(image,0,"en",(value,e)->{error[0]=e;done.countDown();});boolean completed=done.await(20,TimeUnit.SECONDS);reader.close();if(completed)image.recycle();file.delete();
  if(!completed||error[0]==null||error[0] instanceof OfflineTextReader.QualityException)throw new AssertionError("Malformed model not handled as model error");report.append("Malformed model returned controlled error: ").append(error[0].getClass().getSimpleName()).append('\n');
 }
 private void snapshotTiming()throws Exception{
  Bitmap original=Bitmap.createBitmap(1200,900,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(original);canvas.drawColor(Color.WHITE);
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTextSize(40);
  for(int i=0;i<6;i++)canvas.drawText("Modern healthcare improves patient care.",100,120+i*100,paint);
  try{for(int angle:new int[]{0,90}){
   Matrix matrix=new Matrix();matrix.postRotate(angle);Bitmap input=Bitmap.createBitmap(original,0,0,1200,900,matrix,true);
   OfflineTextReader reader=new OfflineTextReader(test.getTargetContext());
   try{for(int run=0;run<2;run++){
    CountDownLatch latch=new CountDownLatch(1);String[] value={""};Exception[] error={null};long start=SystemClock.elapsedRealtime();
    reader.process(input,0,"en",true,(s,e)->{value[0]=s;error[0]=e;latch.countDown();});
    boolean done=latch.await(45,TimeUnit.SECONDS);
    report.append("Snapshot equivalent-content angle=").append(angle).append(" run=").append(run).append(" ms=").append(SystemClock.elapsedRealtime()-start).append('\n');
    if(!done||error[0]!=null||!value[0].contains("patient care"))throw new AssertionError("Snapshot timing fixture: "+error[0]);
   }}finally{reader.close();if(input!=original)input.recycle();}
  }}finally{original.recycle();}
 }
 void run(){try{android.hardware.camera2.CameraManager cameras=(android.hardware.camera2.CameraManager)test.getTargetContext().getSystemService(android.content.Context.CAMERA_SERVICE);for(String id:cameras.getCameraIdList()){int[] caps=cameras.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);boolean depth=false;if(caps!=null)for(int cap:caps)if(cap==android.hardware.camera2.CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT)depth=true;report.append("camera ").append(id).append(" depthOutput=").append(depth).append('\n');}}catch(Exception e){report.append("Depth capability unavailable\n");}
 String[] codes={"en","hi","kn","mr","te"},text={"Modern healthcare improves patient care.","यह एक पुस्तक है और यह मेरा घर है","ಇದು ಒಂದು ಪುಸ್ತಕ ಮತ್ತು ಇದು ನಮ್ಮ ಮನೆ","हे एक पुस्तक आहे आणि हे माझे घर आहे","ఇది ఒక పుస్తకం మరియు ఇది మా ఇల్లు"};for(int i=0;i<codes.length;i++){try{fixture(codes[i],text[i]);passed++;}catch(Throwable e){failed++;report.append("FAIL ").append(codes[i]).append(' ').append(e).append('\n');}}
  try{brokenModel();passed++;}catch(Throwable e){failed++;report.append("FAIL malformed model ").append(e).append("\n");}
  try{exposureChange();passed++;}catch(Throwable e){failed++;report.append("FAIL exposure change ").append(e).append("\n");}
  try{sidewaysText();passed++;}catch(Throwable e){failed++;report.append("FAIL sideways text ").append(e).append("\n");}
  try{snapshotTiming();passed++;}catch(Throwable e){failed++;report.append("FAIL snapshot timing ").append(e).append('\n');}
  Bundle result=new Bundle();result.putString("stream",report+"Passed="+passed+" Failed="+failed+"\n");test.finish(failed==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
 }
}
