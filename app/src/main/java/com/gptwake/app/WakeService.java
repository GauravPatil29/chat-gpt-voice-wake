package com.gptwake.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import android.util.Log;
import java.util.*;

public class WakeService extends Service {
 private final Handler handler=new Handler(Looper.getMainLooper());
 private SpeechRecognizer recognizer;
 private AssistantLauncher assistant;
 private final Handler launchHandler=new Handler(Looper.getMainLooper());
 private boolean active,test;
 private String phrase;
 private int errors,generation;
 private static final String CHANNEL="wake", EVENTS="wake_events";
 private static final long COOLDOWN=5000, VOICE_GRACE=30000;
 public static final String STOP="com.gptwake.app.STOP";
 @Override public IBinder onBind(Intent i){return null;}
 NotificationManager nm(){return getSystemService(NotificationManager.class);}
 void log(String msg){Diagnostics.log(this,msg);}
 PendingIntent ui(){return PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 Notification notification(String msg,boolean ongoing,PendingIntent action){
  Notification.Builder b=new Notification.Builder(this,ongoing?CHANNEL:EVENTS).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("GPT Wake").setContentText(msg).setContentIntent(action).setOngoing(ongoing).setAutoCancel(!ongoing).setOnlyAlertOnce(true);
  if(ongoing)b.addAction(new Notification.Action.Builder(null,"Stop",PendingIntent.getService(this,3,new Intent(this,WakeService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build());
  return b.build();
 }
 void status(String msg){nm().notify(1,notification(msg,true,ui()));}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  nm().createNotificationChannel(new NotificationChannel(CHANNEL,"Wake detection",NotificationManager.IMPORTANCE_LOW));
  nm().createNotificationChannel(new NotificationChannel(EVENTS,"Wake events",NotificationManager.IMPORTANCE_DEFAULT));
  startForeground(1,notification("Listening for wake phrase",true,ui()));
  active=false;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);if(assistant!=null)assistant.cancel();assistant=new AssistantLauncher(this);release();test=i.getBooleanExtra("test",false);
  phrase=normalize(getSharedPreferences("wake",0).getString("phrase","Hey Jarvis"));
  if(phrase.isEmpty()){log("Invalid wake phrase");stopSelf();return START_NOT_STICKY;}
  active=true;errors=0;log("Listening started; SDK="+Build.VERSION.SDK_INT+"; Shizuku="+AssistantLauncher.status());schedule(0);return START_NOT_STICKY;
 }
 void release(){generation++;if(recognizer!=null){SpeechRecognizer r=recognizer;recognizer=null;try{r.cancel();r.destroy();}catch(Exception e){log("Recognizer cleanup failed");}}}
 void schedule(long delay){handler.removeCallbacksAndMessages(null);if(active)handler.postDelayed(this::listen,delay);}
 void listen(){
  if(!active)return;release();final int token=generation;
  try{
   recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
   recognizer.setRecognitionListener(new RecognitionListener(){
    boolean valid(){return active&&generation==token;}
    public void onResults(Bundle b){if(!valid())return;if(!match(b)){errors=0;release();schedule(300);}}
    public void onPartialResults(Bundle b){if(valid())match(b);}
    public void onError(int e){if(valid())retry(e);}
    public void onReadyForSpeech(Bundle b){if(valid())status("Listening for wake phrase");}
    public void onBeginningOfSpeech(){} public void onRmsChanged(float f){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){} public void onEvent(int e,Bundle b){}
   });
   recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true));
   handler.postDelayed(()->{if(active&&generation==token){log("Recognition watchdog restart");release();schedule(500);}},60000);
  }catch(Exception e){retry(SpeechRecognizer.ERROR_CLIENT);}
 }
 void retry(int e){
  release();if(e==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS){log("Microphone permission lost");stopSelf();return;}
  if(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT){errors=0;schedule(500);return;}
  long delay=Math.min(60000,2000L*(1L<<Math.min(5,errors++)));
  log("Recognition error "+e+"; retry in "+delay/1000+"s");status("Waiting for recognition / microphone");schedule(delay);
 }
 static String normalize(String s){return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 boolean match(Bundle b){if(b==null)return false;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a!=null)for(String s:a)if((" "+normalize(s)+" ").contains(" "+phrase+" ")){trigger();return true;}return false;}
 void trigger(){
  release();errors=0;log("Wake phrase detected");
  if(test){nm().notify(2,notification("Wake phrase detected successfully",false,ui()));status("Test cooldown");schedule(COOLDOWN);return;}
  nm().cancel(2);
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()||!getSystemService(PowerManager.class).isInteractive()){
   log("Screen locked/off; notification fallback");fallback();schedule(COOLDOWN);return;
  }
  status("Releasing microphone for assistant");
  final int token=generation;
  launchHandler.postDelayed(()->{
   if(!active||token!=generation)return;
   log("Assistant request: "+AssistantLauncher.status());
   assistant.launch((sent,detail)->{
    if(!active||token!=generation)return;
    log(detail+(sent?"; dispatch accepted, voice UI unverified":"; using fallback"));
    if(!sent)fallback();
    status(sent?"Assistant key sent; resuming in 30 seconds":"Assistant launch failed; retrying listening");
    schedule(sent?VOICE_GRACE:COOLDOWN);
   });
  },750);
 }
 void fallback(){
  Intent i=getPackageManager().getLaunchIntentForPackage("com.openai.chatgpt");
  PendingIntent action=i==null?ui():PendingIntent.getActivity(this,2,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  nm().notify(2,notification(i==null?"Assistant unavailable — check setup":"Assistant launch failed — tap to open ChatGPT",false,action));
 }
 @Override public void onDestroy(){active=false;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);if(assistant!=null)assistant.cancel();release();stopForeground(STOP_FOREGROUND_REMOVE);log("Listening stopped");super.onDestroy();}
}
