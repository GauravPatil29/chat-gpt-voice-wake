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
 private AssistantLauncher assistant;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Shizuku.OnRequestPermissionResultListener permissionListener=(code,result)->handler.post(()->{if(code==42){Diagnostics.log(this,"Shizuku permission result="+result);refresh();}});
 private final Shizuku.OnBinderReceivedListener received=()->handler.post(this::refresh);
 private final Shizuku.OnBinderDeadListener dead=()->handler.post(this::refresh);
 @Override public void onCreate(Bundle b){
  if((getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_NO)setTheme(android.R.style.Theme_Material_Light_NoActionBar);
  super.onCreate(b);prefs=getSharedPreferences("wake",0);assistant=new AssistantLauncher(this);
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);int p=(int)(24*getResources().getDisplayMetrics().density);l.setPadding(p,p,p,p);ScrollView s=new ScrollView(this);s.addView(l);setContentView(s);
  TextView title=new TextView(this);title.setText("GPT Wake 1.5");title.setTextSize(32);l.addView(title);status=new TextView(this);l.addView(status);
  phrase=new EditText(this);phrase.setSingleLine();phrase.setHint("Wake phrase");phrase.setText(prefs.getString("phrase","Hey Jarvis"));l.addView(phrase);
  add(l,"Open Shizuku",()->openPackage("moe.shizuku.privileged.api"));
  add(l,"Authorize Shizuku",this::authorize);
  add(l,"Test assistant launch",()->{
   stopService(new Intent(this,WakeService.class));
   handler.postDelayed(()->{
    Diagnostics.log(this,"Manual test: "+AssistantLauncher.status());
    assistant.launch((sent,detail)->{Diagnostics.log(this,detail);Toast.makeText(this,sent?"Assistant key sent; verify voice UI":detail,Toast.LENGTH_LONG).show();refresh();});
   },750);
  });
  add(l,"Start listening",()->start(false));add(l,"Test phrase (no launch)",()->start(true));
  add(l,"Stop listening",()->{handler.removeCallbacksAndMessages(null);assistant.cancel();stopService(new Intent(this,WakeService.class));refresh();});
  add(l,"View diagnostic logs",()->{String logs=prefs.getString("diagnostics","No events yet");new AlertDialog.Builder(this).setTitle("Diagnostic logs").setMessage(logs).setPositiveButton("Close",null).setNeutralButton("Copy",(d,w)->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GPT Wake logs",logs))).show();});
  add(l,"Digital assistant settings",()->open(Settings.ACTION_VOICE_INPUT_SETTINGS));
  add(l,"Battery optimization settings",()->open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  add(l,"Open ChatGPT",()->openPackage("com.openai.chatgpt"));
  TextView note=new TextView(this);note.setText("Start Shizuku via wireless debugging and authorize GPT Wake. Keep ChatGPT as default assistant. Only KEYCODE_ASSIST (219) is sent. Listening pauses for 30 seconds after dispatch. No overlay or accessibility access. Locked/off screen uses notification fallback.");l.addView(note);
  Shizuku.addRequestPermissionResultListener(permissionListener);Shizuku.addBinderReceivedListener(received);Shizuku.addBinderDeadListener(dead);refresh();
 }
 void add(LinearLayout l,String t,Runnable r){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->r.run());l.addView(b);}
 void open(String a){try{startActivity(new Intent(a));}catch(Exception e){Toast.makeText(this,"Setting unavailable",0).show();}}
 void openPackage(String pkg){Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)startActivity(i);else Toast.makeText(this,"Application unavailable",1).show();}
 void authorize(){
  try{
   if(!Shizuku.pingBinder()){Toast.makeText(this,"Start Shizuku first",1).show();return;}
   if(Shizuku.isPreV11()){Toast.makeText(this,"Update Shizuku",1).show();return;}
   if(AssistantLauncher.ready()){refresh();return;}
   if(Shizuku.shouldShowRequestPermissionRationale()){Toast.makeText(this,"Enable GPT Wake in Shizuku authorized applications",1).show();return;}
   Shizuku.requestPermission(42);
  }catch(RuntimeException e){Toast.makeText(this,"Shizuku unavailable",1).show();}
 }
 @Override protected void onResume(){super.onResume();refresh();}
 void refresh(){if(status!=null)status.setText((SpeechRecognizer.isOnDeviceRecognitionAvailable(this)?"On-device recognition available":"On-device recognition unavailable")+"\nShizuku: "+AssistantLauncher.status());}
 void start(boolean t){test=t;String q=phrase.getText().toString().trim();if(q.isEmpty()){phrase.setError("Enter a phrase");return;}prefs.edit().putString("phrase",q).apply();if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){refresh();return;}if(!t&&!AssistantLauncher.ready()){Toast.makeText(this,"Authorize Shizuku first",1).show();return;}if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);return;}try{startForegroundService(new Intent(this,WakeService.class).putExtra("test",test));status.setText("Listening requested; check service notification");}catch(Exception e){status.setText("Could not start: "+e.getMessage());}}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)start(test);else status.setText("Permission denied; enable it in app settings.");}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);assistant.cancel();Shizuku.removeRequestPermissionResultListener(permissionListener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}
