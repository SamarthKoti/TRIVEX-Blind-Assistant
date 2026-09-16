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
    private Bitmap lastImage;
    private String lastResult;
    private final Handler main=new Handler(Looper.getMainLooper());
    public OfflineTextReader(Context context) { this.context=context.getApplicationContext(); }
    public void process(Bitmap source,int rotation,String code,Callback callback) {
        final long request=cancellation.get();
        worker.execute(() -> {
            Bitmap upright=source;
            String result=""; Exception failure=null;
            try {

                File root=new File(context.getFilesDir(),"ocr"), data=new File(root,"tessdata");
                if(!data.isDirectory() && !data.mkdirs())throw new IOException("Cannot prepare OCR models");
                String language=code.equals("hi")?"hin+eng":code.equals("kn")?"kan+eng":code.equals("mr")?"mar+eng":code.equals("te")?"tel+eng":"eng";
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
                    if(!api.init(root.getAbsolutePath()+File.separator,language))throw new IOException("OCR model could not initialize");
                    loadedLanguage=language;
                    if(lastImage!=null){lastImage.recycle();lastImage=null;}
                }
                }
                if(request!=cancellation.get())throw new CancellationException();
                if(rotation!=0) { Matrix matrix=new Matrix(); matrix.postRotate(rotation); upright=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,true); }
                if(lastImage!=null && upright.sameAs(lastImage)) {
                    result=lastResult;
                } else {
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
                api.setImage(upright); api.getUTF8Text(); result=orderedText();
                if(request==cancellation.get() && (result==null || result.trim().isEmpty())) {
                    api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);
                    api.getUTF8Text(); result=orderedText();
                }
                if(request==cancellation.get()) {
                    if(lastImage!=null)lastImage.recycle();
                    lastImage=upright.copy(Bitmap.Config.ARGB_8888,false);lastResult=result;
                }
                api.clear();
                }
            } catch(Exception error) { failure=error; } catch(LinkageError error) { failure=new IOException("OCR runtime unavailable",error); }
            finally { if(upright!=source)upright.recycle(); }
            final String text=result==null?"":result.trim(); final Exception error=failure;
            main.post(() -> callback.complete(text,error));
        });
    }
    private String orderedText() {
        ResultIterator iterator=api.getResultIterator();
        if(iterator==null)return "";
        java.util.List<ReadingText.Line> lines=new java.util.ArrayList<>();
        final int lineLevel=TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE;
        final int wordLevel=TessBaseAPI.PageIteratorLevel.RIL_WORD;
        java.util.List<ReadingText.Word> words=new java.util.ArrayList<>();
        int[] lineBox=null;float confidence=0;
        try {
            iterator.begin();
            do {
                if(iterator.isAtBeginningOf(lineLevel) || lineBox==null) {
                    if(lineBox!=null)lines.add(new ReadingText.Line(ReadingText.words(words),confidence,lineBox[0],lineBox[1],lineBox[3]));
                    words.clear();lineBox=iterator.getBoundingBox(lineLevel);confidence=iterator.confidence(lineLevel);
                }
                int[] box=iterator.getBoundingBox(wordLevel);
                String word=iterator.getUTF8Text(wordLevel);
                if(box!=null && word!=null)words.add(new ReadingText.Word(word,box[0]));
            } while(iterator.next(wordLevel));
            if(lineBox!=null)lines.add(new ReadingText.Line(ReadingText.words(words),confidence,lineBox[0],lineBox[1],lineBox[3]));
        } finally { iterator.delete(); }
        return ReadingText.ordered(lines);
    }
    public void cancel() { cancellation.incrementAndGet(); synchronized(engineLock) { if(api!=null)api.stop(); } }
    public void whenIdle(Runnable callback) { worker.execute(() -> main.post(callback)); }
    @Override public void close() { worker.execute(() -> { synchronized(engineLock) { if(api!=null){api.recycle();api=null;}if(lastImage!=null){lastImage.recycle();lastImage=null;} } });worker.shutdown(); }
}
