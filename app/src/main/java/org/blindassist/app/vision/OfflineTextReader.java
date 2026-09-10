package org.blindassist.app.vision;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.util.concurrent.*;
/** One OCR task at a time on a worker, with bundled models for five scripts/languages. */
public final class OfflineTextReader implements AutoCloseable {
    public interface Callback { void complete(String text, Exception error); }
    private final Context context;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    public OfflineTextReader(Context context) { this.context=context.getApplicationContext(); }
    public void process(Bitmap source,int rotation,String code,Callback callback) {
        worker.execute(() -> {
            Bitmap upright=source;
            TessBaseAPI api=null; String result=""; Exception failure=null;
            try {
                api=new TessBaseAPI();
                File root=new File(context.getFilesDir(),"ocr"), data=new File(root,"tessdata");
                if(!data.isDirectory() && !data.mkdirs())throw new IOException("Cannot prepare OCR models");
                for(String name:new String[]{"eng","hin","kan","mar","tel"}) {
                    File file=new File(data,name+".traineddata");
                    if(!file.isFile() || file.length()<100000) {
                        try(InputStream input=context.getAssets().open("tessdata/"+name+".traineddata"); OutputStream output=new FileOutputStream(file)) {
                            byte[] buffer=new byte[32768];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
                        }
                    }
                }
                String language=code.equals("hi")?"hin+eng":code.equals("kn")?"kan+eng":code.equals("mr")?"mar+eng":code.equals("te")?"tel+eng":"eng";
                if(!api.init(root.getAbsolutePath()+File.separator,language))throw new IOException("OCR model could not initialize");
                if(rotation!=0) { Matrix matrix=new Matrix(); matrix.postRotate(rotation); upright=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,true); }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
                api.setImage(upright); result=api.getUTF8Text();
                if(result==null || result.trim().isEmpty()) {
                    api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);
                    result=api.getUTF8Text();
                }
            } catch(Exception error) { failure=error; } catch(LinkageError error) { failure=new IOException("OCR runtime unavailable",error); }
            finally { if(api!=null)api.recycle(); if(upright!=source)upright.recycle(); }
            final String text=result==null?"":result.trim(); final Exception error=failure;
            main.post(() -> callback.complete(text,error));
        });
    }
    @Override public void close() { worker.shutdown(); }
}
