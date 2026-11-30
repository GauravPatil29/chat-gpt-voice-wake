package com.gptwake.app;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.SpeechService;
import org.vosk.android.StorageService;
import org.vosk.android.RecognitionListener;

/** Experimental local grammar-constrained ASR. No audio or transcript persistence. */
final class OfflineWakeEngine {
 interface Events { void ready(); void detected(); void failed(String detail); }
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Context context;
 private final String phrase;
 private final Events events;
 private Model model;
 private Recognizer recognizer;
 private SpeechService speech;
 private boolean closed;
 OfflineWakeEngine(Context context,String phrase,Events events){
  this.context=context.getApplicationContext();this.phrase=phrase;this.events=events;
 }
 void start(){
  try{
   StorageService.unpack(context,"model-en-us","wake-model",m->main.post(()->{
    if(closed){m.close();return;}model=m;begin();
   }),e->main.post(()->fail("Model initialization: "+e.getClass().getSimpleName())));
  }catch(Exception|LinkageError e){fail("Offline engine unavailable: "+e.getClass().getSimpleName());}
 }
 private void begin(){
  try{
   String grammar=new JSONArray().put(phrase).put("[unk]").toString();
   recognizer=new Recognizer(model,16000f,grammar);
   speech=new SpeechService(recognizer,16000f);
   if(!speech.startListening(new RecognitionListener(){
    public void onPartialResult(String hypothesis){/* Require a finalized utterance to reduce false triggers. */}
    public void onResult(String hypothesis){check(hypothesis);}
    public void onFinalResult(String hypothesis){check(hypothesis);}
    public void onError(Exception e){main.post(()->fail("Offline recognition: "+e.getClass().getSimpleName()));}
    public void onTimeout(){main.post(()->fail("Offline recognition timeout"));}
   })){fail("Offline microphone start failed");return;}
   events.ready();
  }catch(Exception|LinkageError e){fail("Offline startup: "+e.getClass().getSimpleName());}
 }
 private void check(String json){main.post(()->{
  if(closed)return;
  try{if(WakeService.normalize(new JSONObject(json).optString("text")).equals(phrase))events.detected();}
  catch(Exception ignored){}
 });}
 private void fail(String detail){if(!closed)events.failed(detail);}
 void close(){
  closed=true;
  if(speech!=null){try{speech.stop();speech.shutdown();}catch(RuntimeException ignored){}speech=null;}
  if(recognizer!=null){recognizer.close();recognizer=null;}
  if(model!=null){model.close();model=null;}
 }
}
