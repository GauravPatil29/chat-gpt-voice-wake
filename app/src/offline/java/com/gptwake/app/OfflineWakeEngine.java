package com.gptwake.app;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;
import org.vosk.android.RecognitionListener;

/** Experimental local full-vocabulary ASR. No audio or transcript persistence. */
final class OfflineWakeEngine {
 interface Events { void ready(); void detected(); void failed(String detail); void heard(String text); }
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Context context;
 private final PhraseMatcher matcher;
 private final Events events;
 private final boolean finalOnly;
 private String previousPartial="";
 private long partialSince;
 private boolean triggered;
 private Model model;
 private Recognizer recognizer;
 private SpeechService speech;
 private volatile boolean closed;
 private static final ExecutorService MODEL_LOADER=Executors.newSingleThreadExecutor();
 OfflineWakeEngine(Context context,PhraseMatcher matcher,boolean finalOnly,Events events){
  this.context=context.getApplicationContext();this.matcher=matcher;this.finalOnly=finalOnly;this.events=events;
 }
 void start(){
  MODEL_LOADER.execute(()->{
   if(closed)return;
   try{
    String path=StorageService.sync(context,"model-en-us","wake-model-v2");
    File root=new File(path);
    for(String name:new String[]{"am/final.mdl","conf/model.conf","conf/mfcc.conf","graph/HCLr.fst","graph/Gr.fst"}){
     File component=new File(root,name);if(!component.isFile()||component.length()==0)throw new IOException("Missing "+name);
    }
    if(closed)return;
    Model loaded=new Model(path);
    main.post(()->{
     if(closed){safeClose(loaded);return;}
     model=loaded;begin();
    });
   }catch(Exception|LinkageError e){main.post(()->fail("Offline model initialization: "+e.getClass().getSimpleName()+": "+e.getMessage()));}
  });
 }
 private static void safeClose(Model m){try{m.close();}catch(RuntimeException|LinkageError ignored){}}
 private void begin(){
  try{
   // Full vocabulary avoids forcing unrelated speech into a tiny wake-only grammar.
   recognizer=new Recognizer(model,16000f);
   speech=new SpeechService(recognizer,16000f);
   if(!speech.startListening(new RecognitionListener(){
    public void onPartialResult(String hypothesis){check(hypothesis,true);}
    public void onResult(String hypothesis){check(hypothesis,false);}
    public void onFinalResult(String hypothesis){check(hypothesis,false);}
    public void onError(Exception e){main.post(()->fail("Offline recognition: "+e.getClass().getSimpleName()));}
    public void onTimeout(){main.post(()->fail("Offline recognition timeout"));}
   })){fail("Offline microphone start failed");return;}
   events.ready();
  }catch(Exception|LinkageError e){fail("Offline startup: "+e.getClass().getSimpleName());}
 }
 private void check(String json,boolean partial){main.post(()->{
  if(closed||triggered)return;
  try{
   String text=PhraseMatcher.normalize(new JSONObject(json).optString(partial?"partial":"text"));
   if(!text.isEmpty())events.heard(text);
   if(!partial){previousPartial="";partialSince=0;if(matcher.matches(text))detect();return;}
   if(finalOnly)return;
   // Require an identical matching partial to persist across callbacks for 300ms.
   if(!matcher.matches(text)){previousPartial="";partialSince=0;return;}
   long now=SystemClock.elapsedRealtime();
   if(!text.equals(previousPartial)){previousPartial=text;partialSince=now;return;}
   if(now-partialSince>=300)detect();
  }catch(org.json.JSONException ignored){}
 });}
 private void detect(){if(!closed&&!triggered){triggered=true;events.detected();}}
 private void fail(String detail){if(!closed)events.failed(detail);}
 void close(){
  closed=true;
  if(speech!=null){try{speech.cancel();}catch(RuntimeException|LinkageError ignored){}try{speech.shutdown();}catch(RuntimeException|LinkageError ignored){}speech=null;}
  if(recognizer!=null){try{recognizer.close();}catch(RuntimeException|LinkageError ignored){}recognizer=null;}
  if(model!=null){safeClose(model);model=null;}
 }
}
