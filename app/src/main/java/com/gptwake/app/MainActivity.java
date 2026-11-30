package com.gptwake.app;
import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.provider.Settings;
import android.speech.SpeechRecognizer;
import android.widget.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
 EditText phrase; TextView status; SharedPreferences prefs;
 private boolean test;
 private SeekBar cooldown;
 private Switch eco,offline,pauseScreen,finalOnly,fallbackNotifications;
 private EditText aliases,language;
 private final Runnable updateStatus=new Runnable(){public void run(){refresh();handler.postDelayed(this,2000);}};
 private AssistantLauncher assistant;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Shizuku.OnRequestPermissionResultListener permissionListener=(code,result)->handler.post(()->{if(code==42){Diagnostics.log(this,"Shizuku permission result="+result);refresh();}});
 private final Shizuku.OnBinderReceivedListener received=()->handler.post(this::refresh);
 private final Shizuku.OnBinderDeadListener dead=()->handler.post(this::refresh);
 @Override public void onCreate(Bundle b){
  if((getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_NO)setTheme(android.R.style.Theme_Material_Light_NoActionBar);
  super.onCreate(b);prefs=getSharedPreferences("wake",0);assistant=new AssistantLauncher(this);
  LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);int p=(int)(24*getResources().getDisplayMetrics().density);l.setPadding(p,p,p,p);ScrollView s=new ScrollView(this);s.addView(l);setContentView(s);
  TextView title=new TextView(this);title.setText("GPT Wake 1.9");title.setTextSize(32);title.setTypeface(null,android.graphics.Typeface.BOLD);l.addView(title);status=new TextView(this);l.addView(status);
  phrase=new EditText(this);phrase.setSingleLine();phrase.setHint("Wake phrase");phrase.setText(prefs.getString("phrase","Hey Jarvis"));l.addView(phrase);
  section(l,"Wake detection");
  aliases=new EditText(this);aliases.setHint("Alternative spellings (comma separated)");aliases.setText(prefs.getString("aliases",""));l.addView(aliases);
  language=new EditText(this);language.setSingleLine();language.setHint("Android speech language (e.g. en-IN)");language.setText(prefs.getString("recognition_language",""));l.addView(language);
  finalOnly=new Switch(this);finalOnly.setText("Match final speech results only");finalOnly.setChecked(prefs.getBoolean("final_only",false));l.addView(finalOnly);
  offline=new Switch(this);offline.setText("Offline English wake engine (experimental)");offline.setChecked(BuildConfig.OFFLINE_ENGINE && WakeSettings.vosk(prefs));offline.setEnabled(BuildConfig.OFFLINE_ENGINE);if(!BuildConfig.OFFLINE_ENGINE)offline.setText("Offline engine available in separate offline APK");l.addView(offline);
  eco=new Switch(this);eco.setText("Battery saver — reduce recognition restart frequency");eco.setChecked(WakeSettings.eco(prefs));l.addView(eco);
  pauseScreen=new Switch(this);pauseScreen.setText("Pause listening when screen is off (optional)");pauseScreen.setChecked(prefs.getBoolean("pause_screen",false));l.addView(pauseScreen);
  TextView cooldownLabel=new TextView(this);cooldownLabel.setText("Voice cooldown: "+WakeSettings.grace(prefs)+" seconds");l.addView(cooldownLabel);
  cooldown=new SeekBar(this);cooldown.setMax(170);cooldown.setProgress(WakeSettings.grace(prefs)-10);l.addView(cooldown);
  cooldown.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean fromUser){cooldownLabel.setText("Voice cooldown: "+(v+10)+" seconds");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  section(l,"Notifications");
  fallbackNotifications=new Switch(this);fallbackNotifications.setText("Notify only when assistant cannot open");fallbackNotifications.setChecked(WakeSettings.fallbackNotifications(prefs));l.addView(fallbackNotifications);
  fallbackNotifications.setOnCheckedChangeListener((button,enabled)->{
   prefs.edit().putBoolean("fallback_notifications",enabled).apply();
   if(!enabled)getSystemService(NotificationManager.class).cancel(2);
   else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
   refresh();
  });
  TextView notice=new TextView(this);notice.setText("Silent mode is the default. No wake-event alerts unless enabled. Android requires a foreground-service notification while listening. To hide it from your notification drawer, disable GPT Wake notifications in Android settings. Microphone privacy and Active apps indicators remain visible.");l.addView(notice);
  add(l,"Android notification settings",()->{Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());try{startActivity(i);}catch(ActivityNotFoundException e){open(Settings.ACTION_SETTINGS);}});
  section(l,"Assistant connection");
  add(l,"Open Shizuku",()->openPackage("moe.shizuku.privileged.api"));
  add(l,"Authorize Shizuku",this::authorize);
  add(l,"Test assistant launch",()->{
   stopService(new Intent(this,WakeService.class));
   handler.postDelayed(()->{
    Diagnostics.log(this,"Manual test: "+AssistantLauncher.status());
    assistant.launch((sent,detail)->{Diagnostics.log(this,detail);Toast.makeText(this,sent?"Assistant key sent; verify voice UI":detail,Toast.LENGTH_LONG).show();refresh();});
   },750);
  });
  section(l,"Listening controls");
  add(l,"Start listening",()->start(false));add(l,"Test phrase (no launch)",()->start(true));
  add(l,"Stop listening",()->{handler.removeCallbacksAndMessages(null);assistant.cancel();stopService(new Intent(this,WakeService.class));handler.post(updateStatus);});
  section(l,"Troubleshooting");
  add(l,"View diagnostic logs",()->{String logs=prefs.getString("diagnostics","No events yet");new AlertDialog.Builder(this).setTitle("Diagnostic logs").setMessage(logs).setPositiveButton("Close",null).setNeutralButton("Copy",(d,w)->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GPT Wake logs",logs))).show();});
  add(l,"Battery and session statistics",()->{String report=SessionStats.describe(this);new AlertDialog.Builder(this).setTitle("Battery and session statistics").setMessage(report).setPositiveButton("Close",null).setNeutralButton("Copy",(d,v)->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GPT Wake statistics",report))).show();});
  add(l,"Digital assistant settings",()->open(Settings.ACTION_VOICE_INPUT_SETTINGS));
  add(l,"Battery optimization settings",()->open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  add(l,"Open ChatGPT",()->openPackage("com.openai.chatgpt"));
  TextView note=new TextView(this);note.setText("Start Shizuku via wireless debugging and authorize GPT Wake. Keep ChatGPT as default assistant. Only KEYCODE_ASSIST (219) is sent. Listening pauses for your configured cooldown after dispatch. Settings apply on next Start listening. Offline APK includes Vosk; lightweight APK uses Android recognition. Battery saver may introduce detection gaps. Screen-off pause is separate. No overlay or accessibility access. Locked/off screen skips assistant launch; optional fallback alerts are off by default.");l.addView(note);
  Shizuku.addRequestPermissionResultListener(permissionListener);Shizuku.addBinderReceivedListener(received);Shizuku.addBinderDeadListener(dead);refresh();
 }
 void section(LinearLayout l,String label){TextView t=new TextView(this);t.setText(label);t.setTextSize(19);t.setTypeface(null,android.graphics.Typeface.BOLD);t.setPadding(0,24,0,8);l.addView(t);}
 void add(LinearLayout l,String t,Runnable r){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->r.run());l.addView(b);}
 void open(String a){try{startActivity(new Intent(a));}catch(Exception e){Toast.makeText(this,"Setting unavailable",Toast.LENGTH_SHORT).show();}}
 void openPackage(String pkg){Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)startActivity(i);else Toast.makeText(this,"Application unavailable",Toast.LENGTH_LONG).show();}
 void authorize(){
  try{
   if(!Shizuku.pingBinder()){Toast.makeText(this,"Start Shizuku first",Toast.LENGTH_LONG).show();return;}
   if(Shizuku.isPreV11()){Toast.makeText(this,"Update Shizuku",Toast.LENGTH_LONG).show();return;}
   if(AssistantLauncher.ready()){refresh();return;}
   if(Shizuku.shouldShowRequestPermissionRationale()){Toast.makeText(this,"Enable GPT Wake in Shizuku authorized applications",Toast.LENGTH_LONG).show();return;}
   Shizuku.requestPermission(42);
  }catch(RuntimeException e){Toast.makeText(this,"Shizuku unavailable",Toast.LENGTH_LONG).show();}
 }
 @Override protected void onResume(){super.onResume();handler.removeCallbacks(updateStatus);handler.post(updateStatus);}
 @Override protected void onPause(){handler.removeCallbacks(updateStatus);super.onPause();}
 void refresh(){if(status!=null)status.setText((SpeechRecognizer.isOnDeviceRecognitionAvailable(this)?"On-device recognition available":"On-device recognition unavailable")+"\nShizuku: "+AssistantLauncher.status()+"\nListener: "+(WakeService.running?prefs.getString("service_status","Starting"):"Stopped")+"\nFallback alerts: "+(WakeSettings.fallbackNotifications(prefs)?(getSystemService(NotificationManager.class).areNotificationsEnabled()?"Enabled":"Blocked in Android settings"):"Off (silent mode)"));}
 void start(boolean t){test=t;String q=phrase.getText().toString().trim();if(q.isEmpty()){phrase.setError("Enter a phrase");return;}prefs.edit().putString("phrase",q).putInt("grace_seconds",cooldown.getProgress()+10).putBoolean("eco",eco.isChecked()).putBoolean("vosk",offline.isChecked()).putBoolean("pause_screen",pauseScreen.isChecked()).putString("aliases",aliases.getText().toString()).putString("recognition_language",language.getText().toString().trim()).putBoolean("final_only",finalOnly.isChecked()).apply();if(!offline.isChecked()&&!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){refresh();return;}if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}try{startForegroundService(new Intent(this,WakeService.class).putExtra("test",test));status.setText("Listening requested; check listener status above");}catch(Exception e){status.setText("Could not start: "+e.getMessage());}}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==2){if(g.length==0||g[0]!=PackageManager.PERMISSION_GRANTED){fallbackNotifications.setChecked(false);Toast.makeText(this,"Notifications denied. Listening still works.",Toast.LENGTH_SHORT).show();}refresh();return;}if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)start(test);else if(r==1)status.setText("Microphone permission denied; enable it in app settings.");}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);assistant.cancel();Shizuku.removeRequestPermissionResultListener(permissionListener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}
