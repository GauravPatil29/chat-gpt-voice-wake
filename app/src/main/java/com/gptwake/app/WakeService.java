package com.gptwake.app;

import android.app.*;
import android.content.*;
import android.os.*;
import android.speech.*;
import java.util.*;

public class WakeService extends Service {
 static boolean running;
 static boolean testing;
 static String testHeard="";
 static float wakeScore=Float.NaN,peakScore=Float.NaN;
 private NeuralWakeEngine neural;
 private String engine;
 private float threshold;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private SpeechRecognizer recognizer;
 private OfflineWakeEngine offline;
 private boolean preferOffline,eco,waitingShizuku,pauseScreen;
 private SessionStats stats;
 private boolean waitingScreen;
 private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){if(!active||!pauseScreen)return;if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())&&(recognizer!=null||offline!=null||neural!=null)){release();waitingScreen=true;status("Screen off; listening paused");schedule(5000);}else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())&&waitingScreen){waitingScreen=false;schedule(0);}}};
 private int graceSeconds;
 private String lastStatus="";
 private final rikka.shizuku.Shizuku.OnBinderReceivedListener binderReceived=()->handler.post(()->{if(this.active&&waitingShizuku&&AssistantLauncher.ready()){log("Shizuku reconnected");waitingShizuku=false;schedule(0);}});
 private final rikka.shizuku.Shizuku.OnBinderDeadListener binderDead=()->handler.post(()->{if(this.active&&!this.test)log("Shizuku binder disconnected; next recognition cycle checks authorization");});
 private AssistantLauncher assistant;
 private final Handler launchHandler=new Handler(Looper.getMainLooper());
 private boolean active,test;
 private String phrase,language;
 private PhraseMatcher matcher;
 private boolean finalOnly,waitAudio;
 private long audioWaitUntil;
 private final android.media.AudioManager.AudioRecordingCallback audioCallback=new android.media.AudioManager.AudioRecordingCallback(){@Override public void onRecordingConfigChanged(java.util.List<android.media.AudioRecordingConfiguration> configs){if(active&&waitAudio&&recognizer==null&&offline==null&&neural==null&&SystemClock.elapsedRealtime()>=audioWaitUntil)schedule(0);}};
 private int errors,generation;
 private static final String CHANNEL="wake", EVENTS="wake_events";
 static final int FOREGROUND_ID=1, EVENT_ID=2;
 private static final long COOLDOWN=5000, VOICE_GRACE=30000;
 public static final String STOP="com.gptwake.app.STOP";
 @Override public IBinder onBind(Intent i){return null;}
 NotificationManager nm(){return getSystemService(NotificationManager.class);}
 void log(String msg){Diagnostics.log(this,msg);}
 PendingIntent ui(){return PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 Notification notification(String msg,boolean ongoing,PendingIntent action){
  Notification.Builder b=new Notification.Builder(this,ongoing?CHANNEL:EVENTS).setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("GPT Wake").setContentText(msg).setContentIntent(action).setOngoing(ongoing).setAutoCancel(!ongoing).setOnlyAlertOnce(true).setShowWhen(!ongoing);
  if(ongoing)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
  if(ongoing)b.addAction(new Notification.Action.Builder(null,"Stop",PendingIntent.getService(this,3,new Intent(this,WakeService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build());
  return b.build();
 }
 void status(String msg){if(!msg.equals(lastStatus)){lastStatus=msg;getSharedPreferences("wake",0).edit().putString("service_status",msg).apply();}}
 @Override public void onCreate(){super.onCreate();getSystemService(android.media.AudioManager.class).registerAudioRecordingCallback(audioCallback,handler);IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(screenReceiver,f);rikka.shizuku.Shizuku.addBinderReceivedListener(binderReceived);rikka.shizuku.Shizuku.addBinderDeadListener(binderDead);}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||STOP.equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  NotificationChannel foreground=new NotificationChannel(CHANNEL,"Wake detection",NotificationManager.IMPORTANCE_LOW);
  foreground.setDescription("Required Android microphone foreground service");
  foreground.setSound(null,null);foreground.enableVibration(false);foreground.setShowBadge(false);
  nm().createNotificationChannel(foreground);
  nm().createNotificationChannel(new NotificationChannel(EVENTS,"Wake events",NotificationManager.IMPORTANCE_DEFAULT));
  nm().cancel(EVENT_ID);
  startForeground(FOREGROUND_ID,notification("Wake listener active — tap to manage or stop",true,ui()));
  active=false;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);if(assistant!=null)assistant.cancel();assistant=new AssistantLauncher(this);release();test=i.getBooleanExtra("test",false);testing=test;testHeard="";wakeScore=peakScore=Float.NaN;
  android.content.SharedPreferences prefs=getSharedPreferences("wake",0);
  phrase=normalize(prefs.getString("phrase","Hey Jarvis"));matcher=new PhraseMatcher(phrase,prefs.getString("aliases",""));language=prefs.getString("recognition_language","");finalOnly=prefs.getBoolean("final_only",false);waitAudio=false;audioWaitUntil=0;
  graceSeconds=WakeSettings.grace(prefs);eco=WakeSettings.eco(prefs);engine=EngineChoice.get(prefs);threshold=EngineChoice.threshold(prefs,engine);preferOffline="vosk".equals(engine);pauseScreen=prefs.getBoolean("pause_screen",false);waitingScreen=false;waitingShizuku=false;lastStatus="";if(stats!=null)stats.finish();stats=new SessionStats(this,EngineChoice.label(engine),eco);
  prefs.edit().putBoolean("service_active",true).putString("active_phrase",phrase).putString("active_engine",EngineChoice.label(engine)).apply();
  if(phrase.isEmpty()){log("Invalid wake phrase");stopSelf();return START_NOT_STICKY;}
  active=true;running=true;status("Starting listener");errors=0;log("Listening started; SDK="+Build.VERSION.SDK_INT+"; Shizuku="+AssistantLauncher.status()+"; offline="+preferOffline+"; eco="+eco+"; cooldown="+graceSeconds);schedule(0);return START_NOT_STICKY;
 }
 void release(){if(stats!=null)stats.mic(false);generation++;if(neural!=null){NeuralWakeEngine old=neural;neural=null;old.close();}if(offline!=null){OfflineWakeEngine old=offline;offline=null;old.close();}if(recognizer!=null){SpeechRecognizer r=recognizer;recognizer=null;try{r.cancel();r.destroy();}catch(Exception e){log("Recognizer cleanup failed");}}}
 void schedule(long delay){handler.removeCallbacksAndMessages(null);if(active)handler.postDelayed(this::listen,delay);}
 void listen(){
  if(!active)return;release();final int token=generation;
  if(!test&&!AssistantLauncher.ready()){waitingShizuku=true;status("Waiting for Shizuku authorization");schedule(5000);return;}
  waitingShizuku=false;
  if(pauseScreen&&!getSystemService(PowerManager.class).isInteractive()){waitingScreen=true;status("Screen off; listening paused");schedule(5000);return;}waitingScreen=false;
  if(waitAudio&&SystemClock.elapsedRealtime()<audioWaitUntil&&otherRecording()){status("Waiting for microphone availability");schedule(2000);return;}waitAudio=false;
  if(EngineChoice.neural(engine)){
   status("Preparing "+EngineChoice.label(engine));wakeScore=Float.NaN;
   neural=new NeuralWakeEngine(this,engine,phrase,threshold,new NeuralWakeEngine.Events(){
    public void ready(){if(active&&token==generation){if(stats!=null)stats.mic(true);errors=0;status("Listening — "+EngineChoice.label(engine));}}
    public void score(float value){if(active&&token==generation){wakeScore=value;peakScore=Float.isNaN(peakScore)?value:Math.max(value,peakScore);}}
    public void detected(){if(active&&token==generation)trigger();}
    public void failed(String detail){if(active&&token==generation)neuralFallback(detail);}
   });
   try{neural.start();}catch(RuntimeException|LinkageError e){neuralFallback(e.toString());return;}
   handler.postDelayed(()->{if(active&&token==generation&&lastStatus.startsWith("Preparing"))neuralFallback("Neural initialization timeout");},120000);
   monitorRecognition(token);return;
  }
  if(preferOffline){
   status("Preparing offline English wake engine");
   offline=new OfflineWakeEngine(this,PhraseMatcher.offline(phrase,getSharedPreferences("wake",0).getString("aliases","")),finalOnly,new OfflineWakeEngine.Events(){
    public void heard(String words){if(test&&active&&token==generation)testHeard=words;}
    public void ready(){if(active&&token==generation){if(stats!=null)stats.mic(true);errors=0;status("Listening — offline English");}}
    public void detected(){if(active&&token==generation)trigger();}
    public void failed(String detail){if(active&&token==generation){log(detail+"; using Android engine for this session");preferOffline=false;getSharedPreferences("wake",0).edit().putString("active_engine","Android on-device (fallback)").apply();if(stats!=null)stats.fallback();release();schedule(500);}}
   });try{offline.start();}catch(RuntimeException|LinkageError e){log("Offline startup failed: "+e.getClass().getSimpleName());preferOffline=false;getSharedPreferences("wake",0).edit().putString("active_engine","Android on-device (fallback)").apply();if(stats!=null)stats.fallback();release();schedule(500);return;}
   handler.postDelayed(()->{if(active&&generation==token&&lastStatus.startsWith("Preparing offline")){log("Offline initialization timed out; Android fallback");preferOffline=false;getSharedPreferences("wake",0).edit().putString("active_engine","Android on-device (fallback)").apply();if(stats!=null)stats.fallback();release();schedule(500);}},120000);
   monitorRecognition(token);return;
  }
  try{
   recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
   recognizer.setRecognitionListener(new RecognitionListener(){
    boolean valid(){return active&&generation==token;}
    public void onResults(Bundle b){if(!valid())return;if(!match(b)){errors=0;release();schedule(eco?1500:300);}}
    public void onPartialResults(Bundle b){if(valid()&&!finalOnly)match(b);}
    public void onError(int e){if(valid())retry(e);}
    public void onReadyForSpeech(Bundle b){if(valid()){if(stats!=null)stats.mic(true);status("Listening for wake phrase");}}
    public void onBeginningOfSpeech(){} public void onRmsChanged(float f){} public void onBufferReceived(byte[] b){} public void onEndOfSpeech(){} public void onEvent(int e,Bundle b){}
   });
   Intent request=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,!finalOnly).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
   if(!language.isEmpty())request.putExtra(RecognizerIntent.EXTRA_LANGUAGE,language);
   recognizer.startListening(request);
   handler.postDelayed(()->{if(active&&generation==token){log("Recognition watchdog restart");release();schedule(500);}},60000);
   monitorRecognition(token);
  }catch(Exception e){retry(SpeechRecognizer.ERROR_CLIENT);}
 }
 void neuralFallback(String reason){log(reason+"; using Android recognition for this session");engine="android";preferOffline=false;wakeScore=peakScore=Float.NaN;getSharedPreferences("wake",0).edit().putString("active_engine","Android on-device (fallback)").apply();if(stats!=null)stats.fallback();release();schedule(750);}
 void monitorRecognition(int token){
  if(!pauseScreen&&test)return;
  handler.postDelayed(()->{
   if(!active||generation!=token)return;
   if((pauseScreen&&!getSystemService(PowerManager.class).isInteractive())||(!test&&!AssistantLauncher.ready())){
    release();schedule(0);return;
   }
   monitorRecognition(token);
  },5000);
 }
 void retry(int e){
  if(stats!=null&&e!=SpeechRecognizer.ERROR_NO_MATCH&&e!=SpeechRecognizer.ERROR_SPEECH_TIMEOUT)stats.error();release();if(e==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS){log("Microphone permission lost");stopSelf();return;}
  if(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT){errors=0;schedule(eco?2000:500);return;}
  long delay=Math.min(60000,2000L*(1L<<Math.min(5,errors++)));
  log("Recognition error "+e+"; retry in "+delay/1000+"s");status("Waiting for recognition / microphone");schedule(delay);
 }
 static String normalize(String s){return PhraseMatcher.normalize(s);}
 boolean match(Bundle b){if(b==null)return false;ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);if(a!=null)for(String s:a)if(matcher.matches(s)){trigger();return true;}return false;}
 void trigger(){
  release();errors=0;if(stats!=null)stats.wake();log("Wake phrase detected");
  if(test){status("Test phrase detected successfully");schedule(COOLDOWN);return;}
  nm().cancel(EVENT_ID);
  if(getSystemService(KeyguardManager.class).isKeyguardLocked()||!getSystemService(PowerManager.class).isInteractive()){
   log("Screen locked/off; assistant launch skipped");status("Wake detected while screen locked/off");fallback();schedule(COOLDOWN);return;
  }
  status("Releasing microphone for assistant");
  final int token=generation;
  launchHandler.postDelayed(()->{
   if(!active||token!=generation)return;
   log("Assistant request: "+AssistantLauncher.status());
   assistant.launch((sent,detail)->{
    if(!active||token!=generation)return;
    log(detail+(sent?"; dispatch accepted, voice UI unverified":"; assistant launch failed"));
    if(stats!=null)stats.dispatch(sent);if(!sent)fallback();
    status(sent?"Assistant key sent; resuming in "+graceSeconds+" seconds":"Assistant launch failed; retrying listening");
    if(sent){waitAudio=true;audioWaitUntil=SystemClock.elapsedRealtime()+graceSeconds*1000L+300000;}schedule(sent?graceSeconds*1000L:COOLDOWN);
   });
  },750);
 }
 boolean otherRecording(){
  try{for(android.media.AudioRecordingConfiguration c:getSystemService(android.media.AudioManager.class).getActiveRecordingConfigurations())if(!c.isClientSilenced())return true;}catch(RuntimeException ignored){}
  return false;
 }
 void fallback(){
  if(!WakeSettings.fallbackNotifications(getSharedPreferences("wake",0))){log("Optional fallback notification disabled");return;}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){log("Optional fallback notification suppressed: permission not granted");return;}
  NotificationChannel channel=nm().getNotificationChannel(EVENTS);
  if(!nm().areNotificationsEnabled()||channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE){log("Optional fallback notification blocked in Android settings");return;}
  Intent i=getPackageManager().getLaunchIntentForPackage("com.openai.chatgpt");
  PendingIntent action=i==null?ui():PendingIntent.getActivity(this,2,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  try{nm().notify(EVENT_ID,notification(i==null?"Assistant unavailable — check setup":"Assistant not opened — tap to open ChatGPT",false,action));}catch(SecurityException e){log("Optional fallback notification permission changed");}
 }
 @Override public void onDestroy(){active=false;running=false;testing=false;testHeard="";wakeScore=peakScore=Float.NaN;handler.removeCallbacksAndMessages(null);launchHandler.removeCallbacksAndMessages(null);if(assistant!=null)assistant.cancel();release();getSystemService(android.media.AudioManager.class).unregisterAudioRecordingCallback(audioCallback);rikka.shizuku.Shizuku.removeBinderReceivedListener(binderReceived);rikka.shizuku.Shizuku.removeBinderDeadListener(binderDead);getSharedPreferences("wake",0).edit().putBoolean("service_active",false).putString("service_status","Stopped").apply();if(stats!=null){stats.finish();stats=null;}try{unregisterReceiver(screenReceiver);}catch(IllegalArgumentException ignored){}stopForeground(STOP_FOREGROUND_REMOVE);log("Listening stopped");super.onDestroy();}
}
