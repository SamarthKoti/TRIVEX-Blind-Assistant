package org.blindassist.app;
import android.app.*;import android.os.*;import android.content.Context;import java.io.*;import java.util.*;import org.json.*;import org.blindassist.app.intent.*;import org.blindassist.core.*;
final class SemanticChecks {
 private final Instrumentation test;
 SemanticChecks(Instrumentation test){this.test=test;}
 private String asset(Context c,String name)throws Exception{try(InputStream in=c.getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
 private String asset(String name)throws Exception{return asset(test.getTargetContext(),"semantic/"+name);}
 void run(){JSONObject report=new JSONObject();JSONArray rows=new JSONArray();int infrastructure=0;try(SemanticIntentEngine engine=new SemanticIntentEngine(test.getTargetContext())) {
  long cold=SystemClock.elapsedRealtimeNanos();engine.embed("Where am I now?");report.put("cold_session_and_first_embedding_ms",(SystemClock.elapsedRealtimeNanos()-cold)/1e6);
  JSONArray fixtures=new JSONArray(asset("tokenizer_checks.json"));
  for(int j=0;j<fixtures.length();j++){JSONObject f=fixtures.getJSONObject(j);long[] ids=engine.tokenize(f.getString("text"));JSONArray expected=f.getJSONArray("ids");if(ids.length!=expected.length())throw new AssertionError("tokenizer length");for(int i=0;i<ids.length;i++)if(ids[i]!=expected.getLong(i))throw new AssertionError("tokenizer ids");infrastructure++;}
  java.lang.reflect.Field field=SemanticIntentEngine.class.getDeclaredField("model");field.setAccessible(true);Object session=field.get(engine);
  List<Double> timings=new ArrayList<>();
  for(String suite:new String[]{"calibration","unseen"}){
   JSONArray cases=new JSONArray(suite.equals("calibration")?asset("validation_checks.json"):asset(test.getContext(),"semantic-extra.json"));
   for(int i=0;i<cases.length();i++){JSONObject c=cases.getJSONObject(i);long start=SystemClock.elapsedRealtimeNanos();IntentResult r=engine.classify(c.getString("text"));double ms=(SystemClock.elapsedRealtimeNanos()-start)/1e6;timings.add(ms);if(!r.available)throw new AssertionError("model unavailable");rows.put(new JSONObject().put("suite",suite).put("language",c.getString("language")).put("text",c.getString("text")).put("expected",c.getString("intent")).put("actual",r.intent.name()).put("pass",r.intent.name().equals(c.getString("intent"))).put("score",r.bestScore).put("margin",r.bestScore-r.secondBestScore).put("ms",ms));if(r.confident&&SemanticIntentPolicy.command(r.intent).isEmpty())throw new AssertionError("critical semantic output");}
  }
  int fixed=0;for(String language:new String[]{"hi","kn","mr","te"})for(String phrase:CommandRegistry.phrases(language).keySet()){
   if(AssistantCommand.parse(phrase).kind==AssistantCommand.Kind.NONE)continue;
   SemanticCommandRouter.resolve(phrase,t->{throw new AssertionError("fixed invoked model");});fixed++;
  }
  for(String phrase:new String[]{"open camera","open reading mode","current location","open settings","how to use","back to home","emergency","save contact","close","stop reading","speed up","slow down","fix to one point five"}){SemanticCommandRouter.resolve(phrase,t->{throw new AssertionError("fixed invoked model");});fixed++;}
  report.put("fixed_bypass_passes",fixed);
  int repeat=0;IntentResult baseline=engine.classify("Please read this text for me");for(int i=0;i<100;i++){IntentResult r=engine.classify("Please read this text for me");if(r.intent!=baseline.intent||Math.abs(r.bestScore-baseline.bestScore)>1e-6)throw new AssertionError("unstable repeated inference");repeat++;}report.put("repeat_stability_passes",repeat);
  if(session!=field.get(engine))throw new AssertionError("session reloaded");infrastructure++;
  float[] v=engine.embed("Where am I now?");double norm=0;for(float x:v)norm+=x*x;if(v.length!=384||Math.abs(norm-1)>.0001)throw new AssertionError("embedding norm");infrastructure++;
  for(String text:new String[]{null,""," ","[unk]",new String(new char[513]).replace('\0','a')}){if(engine.classify(text).intent!=AssistantCommand.Kind.NONE)throw new AssertionError("invalid input");infrastructure++;}
  try(SemanticIntentEngine missing=new SemanticIntentEngine(test.getTargetContext(),"missing-semantic/")){if(missing.classify("Where am I?").available)throw new AssertionError("missing assets");infrastructure++;}
  for(AssistantCommand.Kind kind:AssistantCommand.Kind.values())if(SemanticIntentPolicy.command(kind).isEmpty()){if(SemanticIntentPolicy.decide(kind,1,0,.925,.01).confident)throw new AssertionError("allowlist");infrastructure++;}
  Collections.sort(timings);double sum=0;for(double t:timings)sum+=t;
  report.put("device",Build.MANUFACTURER+" "+Build.MODEL).put("api",Build.VERSION.SDK_INT).put("infrastructure_passes",infrastructure).put("mean_ms",sum/timings.size()).put("median_ms",timings.get(timings.size()/2)).put("p95_ms",timings.get((int)Math.ceil(timings.size()*.95)-1)).put("max_ms",timings.get(timings.size()-1)).put("rows",rows);
 }catch(Throwable e){try{report.put("infrastructure_error",e.toString()).put("rows",rows);}catch(Exception ignored){}}
 Bundle result=new Bundle();result.putString("stream",report.toString()+"\n");test.finish(report.has("infrastructure_error")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
 }
}
