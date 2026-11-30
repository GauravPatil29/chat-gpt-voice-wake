package com.gptwake.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.speech.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import android.graphics.PixelFormat;
import java.util.*;

public class WakeService extends Service {
 private final Handler handler=new Handler(Looper.getMainLooper());
 private SpeechRecognizer recognizer;
 private View overlay;
 private final Handler launchHandler=new Handler(Looper.getMainLooper());
 private boolean active,test;
 private String phrase;
 private int errors,generation;
 private static final String CHANNEL="wake", EVENTS="wake_events";
 private static final long COOLDOWN=5000, VOICE_GRACE=30000;
 public static final String STOP="com.gptwake.app.STOP";
 @Override public IBinder onBind(Intent i){return null;}
 NotificationManager nm(){return getSystemService(NotificationManager.class);}
 void log(String msg){
  Log.i("GPTWake",msg);
  android.content.SharedPreferences p=getSharedPreferences("wake",0);
  String s=p.getString("diagnostics","")+new java.text.SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+" "+msg+"\n";
  p.edit().putString("diagnostics",s.substring(Math.max(0,s.length()-12000))).apply();
 }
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
  active=false;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);removeOverlay();release();test=i.getBooleanExtra("test",false);
  phrase=normalize(getSharedPreferences("wake",0).getString("phrase","Hey Jarvis"));
  if(phrase.isEmpty()){log("Invalid wake phrase");stopSelf();return START_NOT_STICKY;}
  active=true;errors=0;log("Listening started; SDK="+Build.VERSION.SDK_INT+"; overlay="+Settings.canDrawOverlays(this)+"; accessibility="+WakeAccessibilityService.connected());schedule(0);return START_NOT_STICKY;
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
  Intent assist=resolveChatGPT();
  if(assist==null){log("ChatGPT not installed or no exported activity");nm().notify(2,notification("ChatGPT unavailable",false,ui()));schedule(COOLDOWN);return;}
  nm().cancel(2);
  status("Paused for ChatGPT voice; resumes in 30 seconds");schedule(VOICE_GRACE);
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()||!getSystemService(PowerManager.class).isInteractive()){
   log("Screen locked or off; using notification");fallback(assist);return;
  }
  if(WakeAccessibilityService.connected()){
   log("Accessibility launcher connected");
   if(WakeAccessibilityService.launch(assist)){log("Accessibility launch request accepted; foreground unverified");launchHandler.postDelayed(()->{if(active)fallback(assist);},4000);return;}
   log("Accessibility launch failed; trying overlay");
  }
  if(!Settings.canDrawOverlays(this)){log("Overlay permission absent");requestLaunch(assist);return;}
  try{
   removeOverlay();
   Button button=new Button(this);button.setText("Opening ChatGPT — tap if needed");button.setAllCaps(false);
   WindowManager.LayoutParams p=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
   p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;p.y=(int)(48*getResources().getDisplayMetrics().density);
   getSystemService(WindowManager.class).addView(button,p);overlay=button;
   button.setOnClickListener(v->{launchHandler.removeCallbacksAndMessages(null);requestLaunch(assist);launchHandler.postDelayed(this::removeOverlay,1000);});
   log("Visible overlay attached");
   launchHandler.postDelayed(()->{if(active&&overlay!=null){log("Overlay visibility="+overlay.isShown());requestLaunch(assist);}},700);
   launchHandler.postDelayed(this::removeOverlay,3500);
  }catch(Exception e){log("Overlay failed: "+e.getClass().getSimpleName());removeOverlay();fallback(assist);}
 }
 Intent resolveChatGPT(){
  String pkg="com.openai.chatgpt";
  for(String action:new String[]{Intent.ACTION_VOICE_COMMAND,Intent.ACTION_ASSIST}){
   Intent i=new Intent(action).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   android.content.pm.ResolveInfo info=getPackageManager().resolveActivity(i,0);
   if(info!=null&&info.activityInfo!=null&&info.activityInfo.exported){log("Resolved "+action+" to "+info.activityInfo.name);return i;}
  }
  log("No exported voice/assist activity resolved; using launcher");
  Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);return i;
 }
 void fallback(Intent assist){
  PendingIntent launch=PendingIntent.getActivity(this,2,assist,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  nm().notify(2,notification("Tap to open ChatGPT if it did not open",false,launch));
 }
 void requestLaunch(Intent assist){
  try{log("Requesting activity: "+assist.getAction());startActivity(assist);log("Launch request returned; actual foreground state unverified");}
  catch(Exception e){log("Launch failed: "+e.getClass().getSimpleName());}
  fallback(assist);
 }
 void removeOverlay(){if(overlay!=null){View v=overlay;overlay=null;try{getSystemService(WindowManager.class).removeView(v);}catch(Exception e){log("Overlay removal: "+e.getClass().getSimpleName());}}}

 @Override public void onDestroy(){active=false;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);removeOverlay();release();stopForeground(STOP_FOREGROUND_REMOVE);log("Listening stopped");super.onDestroy();}
}
