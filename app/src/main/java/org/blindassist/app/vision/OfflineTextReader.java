package org.blindassist.app.vision;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import com.googlecode.tesseract.android.ResultIterator;
import org.blindassist.core.ReadingText;
import java.util.concurrent.*;
/** One OCR task at a time on a worker, with bundled models for five scripts/languages. */
public final class OfflineTextReader implements AutoCloseable {
    public interface Callback { void complete(String text, Exception error); }
    private final Context context;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile TessBaseAPI api;
    private final Object engineLock=new Object();
    private final java.util.concurrent.atomic.AtomicLong cancellation=new java.util.concurrent.atomic.AtomicLong();
    private String loadedLanguage;
    private int textRotation=-1;
    private final FrameQualitySampler qualitySampler=new FrameQualitySampler();
    private final java.util.concurrent.atomic.AtomicBoolean occupied=new java.util.concurrent.atomic.AtomicBoolean();
    private volatile boolean closed;
    public static final class QualityException extends IOException { public QualityException(String message){super(message);} }
    private Bitmap lastImage;
    private String lastResult;
    private int imageWidth,imageHeight;private volatile String alignment="";
    private int horizontalLines,measuredLines;
    public String alignment(){return alignment;}
    private volatile org.blindassist.core.ReadingContent.Boundary boundary=org.blindassist.core.ReadingContent.Boundary.UNCERTAIN;
    public org.blindassist.core.ReadingContent.Boundary boundary(){return boundary;}
    private final Handler main=new Handler(Looper.getMainLooper());
    public OfflineTextReader(Context context) { this.context=context.getApplicationContext(); }
    public void process(Bitmap source,int rotation,String code,Callback callback) { process(source,rotation,code,false,callback); }
    public void process(Bitmap source,int rotation,String code,boolean snapshot,Callback callback) {
        if(closed||!occupied.compareAndSet(false,true)){main.post(()->callback.complete("",new IOException("Reader is busy or closed")));return;}
        final long request=cancellation.get();
        worker.execute(() -> {
            final long started=SystemClock.elapsedRealtime();long rotateMs=0,preprocessMs=0,ocrStarted=0;
            Bitmap upright=source,enhanced=null;
            String result=""; Exception failure=null;
            try {

                if(request!=cancellation.get())throw new CancellationException();
                if(rotation!=0) { Matrix matrix=new Matrix(); matrix.postRotate(rotation); upright=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,true); }
                rotateMs=SystemClock.elapsedRealtime()-started;
                org.blindassist.core.FrameQuality quality=qualitySampler.sample(upright);
                if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Quality usable="+quality.usable+" stable="+quality.stable+" motion="+Math.round(quality.motion)+" brightness="+Math.round(quality.brightness));
                // Pixel differences also measure exposure and page translation, not blur.
                // Reading uses image usability and OCR agreement, not inter-frame motion.
                if(!quality.usable)throw new QualityException(quality.guidance());
                File root=new File(context.getFilesDir(),"ocr"), data=new File(root,"tessdata");
                if(!data.isDirectory() && !data.mkdirs())throw new IOException("Cannot prepare OCR models");
                String language=org.blindassist.core.ReadingLanguage.models(code);
                for(String name:language.split("\\+")) {
                    File file=new File(data,name+".traineddata");
                    if(!file.isFile() || file.length()<100000) {
                        try(InputStream input=context.getAssets().open("tessdata/"+name+".traineddata"); OutputStream output=new FileOutputStream(file)) {
                            byte[] buffer=new byte[32768];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                        }
                    }
                }
                synchronized(engineLock) {
                if(api==null || !language.equals(loadedLanguage)) {
                    if(api!=null)api.recycle();
                    api=new TessBaseAPI();
                    loadedLanguage=null;textRotation=-1;
                    if(!api.init(root.getAbsolutePath()+File.separator,language))throw new IOException("OCR model could not initialize");
                    loadedLanguage=language;
                    if(lastImage!=null){lastImage.recycle();lastImage=null;}
                }
                }
                if(request!=cancellation.get())throw new CancellationException();
                
                if(!snapshot && lastImage!=null && upright.sameAs(lastImage)) {
                    result=lastResult;
                } else {
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
                // Mild contrast enhancement only; no speculative crop or perspective warp.
                if(quality.contrast<35){enhanced=Bitmap.createBitmap(upright.getWidth(),upright.getHeight(),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(enhanced);Paint paint=new Paint();paint.setColorFilter(new ColorMatrixColorFilter(new float[]{1.1f,0,0,0,-12,0,1.1f,0,0,-12,0,0,1.1f,0,-12,0,0,0,1,0}));canvas.drawBitmap(upright,0,0,paint);}
                ocrStarted=SystemClock.elapsedRealtime();preprocessMs=ocrStarted-started-rotateMs;
                Candidate chosen=readOrientation(enhanced==null?upright:enhanced,request,snapshot);result=chosen.text;alignment=chosen.alignment;boundary=chosen.boundary;
                // Re-reading the identical pixels with identical settings is not independent
                // verification. Only compare when enhancement actually changed the input.
                if(snapshot&&enhanced!=null&&result!=null&&!result.trim().isEmpty()){
                    Candidate original=readAt(upright,chosen.rotation);
                    // Enhancement is an alternative input, not an independent truth oracle.
                    // Keep one whole observed result, favoring the stronger OCR evidence.
                    if(original.score()>chosen.score()){chosen=original;result=chosen.text;}
                }
                boundary=chosen.boundary;alignment=chosen.alignment;
                if(request==cancellation.get()) {
                    if(lastImage!=null)lastImage.recycle();
                    lastImage=upright.copy(Bitmap.Config.ARGB_8888,false);lastResult=result;
                }
                api.clear();
                }
            } catch(Exception error) { failure=error; } catch(LinkageError error) { failure=new IOException("OCR runtime unavailable",error); }
            finally { if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReading","OCR stages snapshot="+snapshot+" size="+source.getWidth()+"x"+source.getHeight()+" rotation="+rotation+" rotateMs="+rotateMs+" prepareMs="+preprocessMs+" ocrMs="+(ocrStarted==0?0:SystemClock.elapsedRealtime()-ocrStarted)+" totalMs="+(SystemClock.elapsedRealtime()-started));if(enhanced!=null)enhanced.recycle();if(upright!=source)upright.recycle();occupied.set(false); }
            final String text=result==null?"":result.trim(); final Exception error=failure;
            main.post(() -> callback.complete(text,error));
        });
    }
    private static final class Candidate {
        final String text,alignment;final int rotation,confidence;final long letters;final double horizontal;
        final org.blindassist.core.ReadingContent.Boundary boundary;
        Candidate(String text,String alignment,int rotation,int confidence,double horizontal,org.blindassist.core.ReadingContent.Boundary boundary){this.text=text;this.alignment=alignment;this.rotation=rotation;this.confidence=confidence;this.horizontal=horizontal;this.boundary=boundary;letters=text.codePoints().filter(Character::isLetterOrDigit).count();}
        double score(){return Math.min(letters,300)*(double)confidence*confidence*horizontal*horizontal;}
    }
    private Candidate readAt(Bitmap image,int rotation){
        Bitmap rotated=image;
        long started=SystemClock.elapsedRealtime(),rotatedAt=started,ocrAt=started,postAt=started;
        try{
            if(rotation!=0){Matrix m=new Matrix();m.postRotate(rotation);rotated=Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),m,true);}
            rotatedAt=SystemClock.elapsedRealtime();
            imageWidth=rotated.getWidth();imageHeight=rotated.getHeight();alignment="";
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);api.setImage(rotated);api.getUTF8Text();ocrAt=SystemClock.elapsedRealtime();String value=orderedText();postAt=SystemClock.elapsedRealtime();
            if(value.isEmpty()){api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);api.getUTF8Text();value=orderedText();}
            return new Candidate(value,alignment,rotation,api.meanConfidence(),measuredLines==0?0:(double)horizontalLines/measuredLines,boundary);
        }finally{if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Orientation angle="+rotation+" rotateMs="+(rotatedAt-started)+" ocrMs="+(ocrAt-rotatedAt)+" orderMs="+(postAt-ocrAt)+" totalMs="+(SystemClock.elapsedRealtime()-started));if(rotated!=image)rotated.recycle();}
    }
    private Candidate readOrientation(Bitmap image,long request,boolean snapshot){
        Candidate first=readAt(image,textRotation<0?0:textRotation),best=first;
        // Live frames already have CameraX orientation applied. Search alternatives
        // only when that result is weak; preserve Snapshot's exhaustive first search.
        if((snapshot&&textRotation<0)||first.confidence<60||first.letters<30||first.horizontal<.7){
            for(int angle:new int[]{0,90,180,270}){
                if(request!=cancellation.get())throw new CancellationException();
                if(angle==first.rotation)continue;
                Candidate other=readAt(image,angle);if(other.confidence>=55&&other.letters>=12&&other.horizontal>=.7&&other.score()>best.score()*1.2)best=other;
            }
        }
        textRotation=best.confidence>=55&&best.letters>=12&&best.horizontal>=.7?best.rotation:-1;
        if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexReading","Text rotation="+best.rotation+" confidence="+best.confidence);
        return best;
    }
    private String orderedText() {
        horizontalLines=measuredLines=0;
        ResultIterator iterator=api.getResultIterator();
        if(iterator==null)return "";
        java.util.List<ReadingText.Line> lines=new java.util.ArrayList<>();
        final int lineLevel=TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE;
        final int wordLevel=TessBaseAPI.PageIteratorLevel.RIL_WORD;
        java.util.List<ReadingText.Word> words=new java.util.ArrayList<>();
        int[] lineBox=null;float confidence=0;int left=Integer.MAX_VALUE,top=Integer.MAX_VALUE,right=0,bottom=0,count=0;double heights=0;
        try {
            iterator.begin();
            do {
                if(iterator.isAtBeginningOf(lineLevel) || lineBox==null) {
                    if(lineBox!=null)lines.add(new ReadingText.Line(ReadingText.words(words),confidence,lineBox[0],lineBox[1],lineBox[3],lineBox[2]));
                    words.clear();lineBox=iterator.getBoundingBox(lineLevel);confidence=iterator.confidence(lineLevel);
                    if(lineBox!=null&&confidence>=35){measuredLines++;if(lineBox[2]-lineBox[0]>=lineBox[3]-lineBox[1])horizontalLines++;}
                    if(lineBox!=null&&confidence>=60){left=Math.min(left,lineBox[0]);top=Math.min(top,lineBox[1]);right=Math.max(right,lineBox[2]);bottom=Math.max(bottom,lineBox[3]);count++;heights+=lineBox[3]-lineBox[1];}
                }
                int[] box=iterator.getBoundingBox(wordLevel);
                String word=iterator.getUTF8Text(wordLevel);
                if(box!=null && word!=null)words.add(new ReadingText.Word(word,box[0]));
            } while(iterator.next(wordLevel));
            if(lineBox!=null)lines.add(new ReadingText.Line(ReadingText.words(words),confidence,lineBox[0],lineBox[1],lineBox[3],lineBox[2]));
        } finally { iterator.delete(); }
        boundary=org.blindassist.core.ReadingContent.boundary(left,top,right,bottom,imageWidth,imageHeight,count);
        alignment=org.blindassist.core.ReadingAlignment.guidance(left,top,right,bottom,imageWidth,imageHeight,count,count==0?0:heights/count);
        return ReadingText.ordered(lines);
    }
    public void cancel() { cancellation.incrementAndGet(); synchronized(engineLock) { if(api!=null)api.stop(); } }
    public void whenIdle(Runnable callback) { if(closed){main.post(callback);return;}worker.execute(() -> main.post(callback)); }
    @Override public void close() { if(closed)return;closed=true;cancel();worker.execute(() -> { synchronized(engineLock) { if(api!=null){api.recycle();api=null;}if(lastImage!=null){lastImage.recycle();lastImage=null;} } });worker.shutdown(); }
}
