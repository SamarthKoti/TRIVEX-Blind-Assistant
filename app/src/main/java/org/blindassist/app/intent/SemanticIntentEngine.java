package org.blindassist.app.intent;
import android.content.Context;
import ai.onnxruntime.*;
import ai.onnxruntime.extensions.OrtxPackage;
import org.blindassist.core.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Worker-owned sessions, loaded once; no Android actions or network access. */
public final class SemanticIntentEngine implements AutoCloseable {
    private final Context context;
    private final String assetPrefix;
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private OrtSession tokenizer,model;
    private boolean attempted;
    private JSONObject vectors;
    private double minimum,margin;
    public SemanticIntentEngine(Context context){this(context,"semantic/");}
    public SemanticIntentEngine(Context context,String assetPrefix){this.context=context.getApplicationContext();this.assetPrefix=assetPrefix;}
    private byte[] asset(String name)throws IOException {try(InputStream in=context.getAssets().open(assetPrefix+name)){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;while((count=in.read(bytes))!=-1)out.write(bytes,0,count);return out.toByteArray();}}
    private JSONObject json(String name)throws Exception{return new JSONObject(new String(asset(name),StandardCharsets.UTF_8));}
    private void load()throws Exception {
        if(model!=null)return;
        if(attempted)throw new IOException("Semantic model unavailable");attempted=true;
        JSONObject metadata=json("metadata.json");minimum=metadata.getDouble("min_confidence");margin=metadata.getDouble("min_margin");vectors=json("intent_embeddings.json");
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);options.registerCustomOpLibrary(OrtxPackage.getLibraryPath());
            tokenizer=env.createSession(asset("tokenizer.onnx"),options);
            // File-backed weights avoid a second 118 MB Java byte array.
            File file=new File(context.getNoBackupFilesDir(),"semantic-"+metadata.getJSONObject("sha256").getString("model.onnx")+".onnx");
            if(!file.exists()) {
                File temporary=new File(file.getPath()+".tmp");
                try(InputStream in=context.getAssets().open(assetPrefix+"model.onnx");OutputStream out=new FileOutputStream(temporary)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
                if(!temporary.renameTo(file))throw new IOException("Cannot prepare semantic weights");
            }
            model=env.createSession(file.getPath(),options);
        } catch(Exception e){close();throw e;}
    }
    public synchronized long[] tokenize(String text)throws Exception {
        load();try(OnnxTensor input=OnnxTensor.createTensor(env,new String[]{"query: "+text});OrtSession.Result result=tokenizer.run(Collections.singletonMap("inputs",input))) {
            int[] raw=(int[])result.get(0).getValue();long[] ids=new long[raw.length];for(int i=0;i<raw.length;i++)ids[i]=raw[i];return ids;
        }
    }
    public synchronized float[] embed(String text)throws Exception {
        long[] ids=tokenize(text);if(ids.length>128)throw new IllegalArgumentException("Text exceeds token budget");
        long[][] tokens={ids},mask=new long[1][ids.length],types=new long[1][ids.length];Arrays.fill(mask[0],1);
        try(OnnxTensor input=OnnxTensor.createTensor(env,tokens);OnnxTensor attention=OnnxTensor.createTensor(env,mask);OnnxTensor segments=OnnxTensor.createTensor(env,types)) {
            Map<String,OnnxTensor> inputs=new HashMap<>();inputs.put("input_ids",input);inputs.put("attention_mask",attention);inputs.put("token_type_ids",segments);
            try(OrtSession.Result result=model.run(inputs)) {
                float[][] sequence=((float[][][])result.get(0).getValue())[0];float[] vector=new float[384];
                for(float[] token:sequence)for(int i=0;i<vector.length;i++)vector[i]+=token[i]/sequence.length;
                double norm=0;for(float x:vector)norm+=x*x;if(!Double.isFinite(norm)||norm<=0)throw new IOException("Invalid embedding");
                norm=Math.sqrt(norm);for(int i=0;i<vector.length;i++)vector[i]/=norm;return vector;
            }
        }
    }
    public synchronized IntentResult classify(String text) {
        if(!SemanticIntentPolicy.validText(text))return IntentResult.none(true);
        try {
            float[] query=embed(text);double best=-2,second=-2;AssistantCommand.Kind kind=AssistantCommand.Kind.NONE;
            Iterator<String> keys=vectors.keys();while(keys.hasNext()) {
                String key=keys.next();AssistantCommand.Kind candidate=AssistantCommand.Kind.valueOf(key);
                if(SemanticIntentPolicy.command(candidate).isEmpty())continue;
                JSONArray centroids=vectors.getJSONArray(key);double score=-2;
                for(int j=0;j<centroids.length();j++) {JSONArray vector=centroids.getJSONArray(j);double cosine=0;for(int i=0;i<query.length;i++)cosine+=query[i]*vector.getDouble(i);score=Math.max(score,cosine);}
                if(score>best){second=best;best=score;kind=candidate;}else second=Math.max(second,score);
            }
            return SemanticIntentPolicy.decide(kind,best,second,minimum,margin);
        } catch(Exception|LinkageError failure) {
            if(org.blindassist.app.BuildConfig.DEBUG)android.util.Log.d("TrivexSemantic","Unavailable: "+failure.getClass().getSimpleName());
            return IntentResult.none(false);
        }
    }
    @Override public synchronized void close(){try{if(model!=null)model.close();}catch(Exception ignored){}try{if(tokenizer!=null)tokenizer.close();}catch(Exception ignored){}model=null;tokenizer=null;}
}
