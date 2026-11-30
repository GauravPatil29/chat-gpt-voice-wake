package com.gptwake.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.provider.Settings;
import android.speech.SpeechRecognizer;
import android.view.*;
import android.widget.*;
import rikka.shizuku.Shizuku;

/** Native UI with a dashboard, settings and diagnostics. No additional dependencies. */
public class MainActivity extends Activity {
 private SharedPreferences prefs;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,1500);}};
 private AssistantLauncher assistant;
 private EditText phrase,aliases,language;
 private Switch eco,pauseScreen,finalOnly,fallbackNotifications;
 private Spinner enginePicker;
 private SeekBar thresholdBar;
 private TextView scoreView;
 private String selectedEngine="android";
 private float owwThreshold,sherpaThreshold;
 private SeekBar cooldown;
 private TextView heading,listenerTitle,listenerDetail,phraseSummary,engineSummary,connection,notificationSummary,permissionSummary,diagnosticStatus;
 private Button primary;
 private LinearLayout[] pages=new LinearLayout[3];
 private Button[] tabs=new Button[3];
 private int selected=0;
 private int bg,surface,text,muted,accent,onAccent,border,soft;
 private boolean test,starting;
 private final Shizuku.OnRequestPermissionResultListener permissionListener=(code,result)->handler.post(()->{if(code==42){Diagnostics.log(this,"Shizuku permission result="+result);refresh();}});
 private final Shizuku.OnBinderReceivedListener received=()->handler.post(this::refresh);
 private final Shizuku.OnBinderDeadListener dead=()->handler.post(this::refresh);

 @Override public void onCreate(Bundle b){
  boolean dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
  if(!dark)setTheme(android.R.style.Theme_Material_Light_NoActionBar);
  super.onCreate(b);
  bg=Color.parseColor(dark?"#111615":"#F5F7F5");surface=Color.parseColor(dark?"#1C2521":"#FFFFFF");
  text=Color.parseColor(dark?"#EAF1EB":"#18231D");muted=Color.parseColor(dark?"#B1C2B7":"#53655B");
  accent=Color.parseColor(dark?"#9CDBB5":"#12663E");onAccent=Color.parseColor(dark?"#103A24":"#FFFFFF");
  border=Color.parseColor(dark?"#3A4B40":"#DCE6DE");soft=Color.parseColor(dark?"#263C30":"#E2F1E7");
  prefs=getSharedPreferences("wake",0);assistant=new AssistantLauncher(this);
  LinearLayout root=column();root.setBackgroundColor(bg);
  root.setOnApplyWindowInsetsListener((view,insets)->{
   android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
  });
  LinearLayout header=column();header.setPadding(dp(20),dp(16),dp(20),dp(12));root.addView(header);
  TextView brand=label("GPT Wake",28,text,true);header.addView(brand);
  header.addView(label("VOICE SHORTCUT  •  "+(BuildConfig.OFFLINE_ENGINE?"OFFLINE":"LITE")+"  •  v"+BuildConfig.VERSION_NAME,11,muted,true));
  FrameLayout content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
  for(int i=0;i<3;i++){
   ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
   pages[i]=column();pages[i].setPadding(dp(20),dp(4),dp(20),dp(20));scroll.addView(pages[i]);content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
  }
  dashboard(pages[0]);settings(pages[1]);diagnostics(pages[2]);
  LinearLayout nav=new LinearLayout(this);nav.setOrientation(LinearLayout.HORIZONTAL);nav.setPadding(dp(12),dp(6),dp(12),dp(10));nav.setBackgroundColor(surface);
  String[] names={"Home","Settings","Diagnostics"};
  for(int i=0;i<3;i++){final int index=i;Button tab=button(names[i],false,()->show(index));tabs[i]=tab;LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);lp.setMargins(dp(3),0,dp(3),0);nav.addView(tab,lp);}
  root.addView(nav);
  // The content/decor must exist before accessing a WindowInsetsController.
  // Resolve from the attached view, not PhoneWindow (which can throw before decor creation).
  root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   @Override public void onViewAttachedToWindow(View v){
    v.removeOnAttachStateChangeListener(this);
    WindowInsetsController controller=v.getWindowInsetsController();
    if(controller!=null){
     int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
     controller.setSystemBarsAppearance(dark?0:mask,mask);
    }
    v.requestApplyInsets();
   }
   @Override public void onViewDetachedFromWindow(View v){}
  });
  setContentView(root);
  show(b==null?0:b.getInt("tab",0));
  Shizuku.addRequestPermissionResultListener(permissionListener);Shizuku.addBinderReceivedListener(received);Shizuku.addBinderDeadListener(dead);refresh();
 }
 private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private GradientDrawable shape(int color,int stroke,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
 private TextView label(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(2),1f);return t;}
 private void space(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
 private void caption(LinearLayout l,String value){l.addView(label(value,14,muted,false));}
 private void section(LinearLayout l,String value){space(l,12);l.addView(label(value,18,text,true));space(l,8);}
 private LinearLayout card(LinearLayout parent){LinearLayout l=column();l.setPadding(dp(16),dp(16),dp(16),dp(16));l.setBackground(shape(surface,border,20));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);parent.addView(l,lp);return l;}
 private Button button(String value,boolean filled,Runnable action){
  Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(15);b.setTextColor(filled?onAccent:text);b.setMinHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22788880),shape(filled?accent:surface,filled?0:border,16),null));
  b.setOnClickListener(v->action.run());return b;
 }
 private void action(LinearLayout l,String value,boolean filled,Runnable r){Button b=button(value,filled,r);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);l.addView(b,lp);}
 private EditText input(LinearLayout l,String title,String hint,String value){
  space(l,12);l.addView(label(title,14,text,true));EditText e=new EditText(this);e.setTextColor(text);e.setHintTextColor(muted);e.setTextSize(16);e.setHint(hint);e.setText(value);e.setSingleLine(true);e.setPadding(dp(12),dp(12),dp(12),dp(12));e.setBackground(shape(bg,border,12));l.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
 }
 private Switch toggle(LinearLayout l,String name,String detail,boolean value){
  space(l,12);Switch s=new Switch(this);s.setText(name);s.setTextSize(16);s.setTextColor(text);s.setChecked(value);s.setMinHeight(dp(48));l.addView(s,new LinearLayout.LayoutParams(-1,-2));caption(l,detail);return s;
 }
 private void show(int index){
  selected=Math.max(0,Math.min(2,index));for(int i=0;i<3;i++){((View)pages[i].getParent()).setVisibility(i==selected?View.VISIBLE:View.GONE);tabs[i].setTextColor(i==selected?accent:muted);tabs[i].setTypeface(Typeface.DEFAULT,i==selected?Typeface.BOLD:Typeface.NORMAL);tabs[i].setBackground(new RippleDrawable(ColorStateList.valueOf(0x22788880),shape(i==selected?soft:surface,0,16),null));tabs[i].setSelected(i==selected);}
  refresh();
 }
 private void dashboard(LinearLayout l){
  LinearLayout hero=card(l);hero.setBackground(shape(soft,0,24));hero.addView(label("WAKE LISTENER",12,muted,true));
  space(hero,10);listenerTitle=label("Stopped",30,text,true);hero.addView(listenerTitle);listenerDetail=label("Start when you're ready.",15,muted,false);hero.addView(listenerDetail);scoreView=label("",14,muted,false);hero.addView(scoreView);
  space(hero,16);primary=button("Start listening",true,()->{if(WakeService.running||starting)stopListening();else start(false);});hero.addView(primary,new LinearLayout.LayoutParams(-1,dp(56)));
  section(l,"Your wake phrase");LinearLayout wake=card(l);phraseSummary=label("",24,text,true);wake.addView(phraseSummary);engineSummary=label("",14,muted,false);wake.addView(engineSummary);action(wake,"Edit wake settings",false,()->show(1));
  section(l,"Connection");LinearLayout connect=card(l);connection=label("",16,text,true);connect.addView(connection);permissionSummary=label("",14,muted,false);connect.addView(permissionSummary);action(connect,"Open Shizuku",false,()->openPackage("moe.shizuku.privileged.api"));action(connect,"Authorize Shizuku",false,this::authorize);action(connect,"Test assistant launch",false,this::manualTest);
  LinearLayout privacy=card(l);privacy.addView(label("Notifications & privacy",17,text,true));notificationSummary=label("",14,muted,false);privacy.addView(notificationSummary);action(privacy,"Notification settings",false,this::notifications);
 }
 private void settings(LinearLayout l){
  section(l,"Wake phrase");LinearLayout wake=card(l);
  phrase=input(wake,"Primary phrase","Hey Jarvis",prefs.getString("phrase","Hey Jarvis"));
  aliases=input(wake,"Alternative spellings","Separate with commas",prefs.getString("aliases",""));
  language=input(wake,"Recognition language","en-IN (optional)",prefs.getString("recognition_language",""));
  finalOnly=toggle(wake,"Final results only","May reduce false triggers at the cost of response time.",prefs.getBoolean("final_only",false));
  section(l,"Recognition & battery");LinearLayout engine=card(l);
  selectedEngine=EngineChoice.get(prefs);owwThreshold=EngineChoice.threshold(prefs,"oww");sherpaThreshold=EngineChoice.threshold(prefs,"sherpa");
  engine.addView(label("Wake engine",16,text,true));enginePicker=new Spinner(this);
  String[] labels=BuildConfig.OFFLINE_ENGINE?EngineChoice.LABELS:new String[]{EngineChoice.LABELS[0]};
  ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);enginePicker.setAdapter(adapter);enginePicker.setSelection(EngineChoice.index(selectedEngine));engine.addView(enginePicker,new LinearLayout.LayoutParams(-1,dp(52)));
  caption(engine,"openWakeWord: fixed Hey Jarvis. Sherpa presets: Hey Jarvis, Hey Friday, Hey Atlas, Hey Nova, Hello Computer, Hey Computer. Other phrases use Android or Vosk.");
  TextView thresholdLabel=label("",15,text,true);engine.addView(thresholdLabel);
  thresholdBar=new SeekBar(this);thresholdBar.setMax(90);engine.addView(thresholdBar);
  thresholdBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){float t=(v+5)/100f;if(user){if("oww".equals(selectedEngine))owwThreshold=t;else if("sherpa".equals(selectedEngine))sherpaThreshold=t;}thresholdLabel.setText(String.format(java.util.Locale.US,"Detection threshold: %.2f",t));}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  enginePicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> parent,View view,int pos,long id){selectedEngine=EngineChoice.IDS[pos];boolean neural=EngineChoice.neural(selectedEngine);thresholdBar.setVisibility(neural?View.VISIBLE:View.GONE);thresholdLabel.setVisibility(neural?View.VISIBLE:View.GONE);thresholdBar.setProgress(Math.round(("sherpa".equals(selectedEngine)?sherpaThreshold:owwThreshold)*100)-5);}public void onNothingSelected(android.widget.AdapterView<?> parent){}});
  caption(engine,"Lower threshold increases sensitivity. openWakeWord scores are not calibrated probabilities. Sherpa exposes detection, not live confidence.");
  eco=toggle(engine,"Battery saver","Longer recognition restart intervals may miss phrases.",WakeSettings.eco(prefs));
  pauseScreen=toggle(engine,"Pause when screen is off","Optional. Locked-screen assistant activation remains restricted.",prefs.getBoolean("pause_screen",false));
  space(engine,12);TextView seconds=label("Voice cooldown: "+WakeSettings.grace(prefs)+" seconds",16,text,true);engine.addView(seconds);
  cooldown=new SeekBar(this);cooldown.setMax(170);cooldown.setProgress(WakeSettings.grace(prefs)-10);cooldown.setProgressTintList(ColorStateList.valueOf(accent));cooldown.setThumbTintList(ColorStateList.valueOf(accent));cooldown.setContentDescription("Voice cooldown in seconds");engine.addView(cooldown);
  cooldown.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int v,boolean user){seconds.setText("Voice cooldown: "+(v+10)+" seconds");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  section(l,"Notifications");LinearLayout n=card(l);
  fallbackNotifications=toggle(n,"Failure alerts","Off by default. Notification permission is optional.",WakeSettings.fallbackNotifications(prefs));
  fallbackNotifications.setOnCheckedChangeListener((button,enabled)->{
   prefs.edit().putBoolean("fallback_notifications",enabled).apply();
   if(!enabled)getSystemService(NotificationManager.class).cancel(WakeService.EVENT_ID);
   else if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
   refresh();
  });
  caption(n,"Android requires a microphone foreground-service notification. You can hide it using system notification settings. System privacy indicators remain.");
  action(n,"Android notification settings",false,this::notifications);
  action(l,"Save settings",true,()->{if(saveSettings()){toast(WakeService.running?"Saved. Stop and start listening to apply recognition changes.":"Settings saved.");show(0);}});
  caption(l,"Recognition settings apply on the next start. Failure alert changes apply immediately.");
 }
 private void diagnostics(LinearLayout l){
  section(l,"Test & troubleshoot");LinearLayout d=card(l);diagnosticStatus=label("",15,muted,false);d.addView(diagnosticStatus);
  action(d,"Test wake phrase (no assistant)",false,()->start(true));action(d,"Test assistant launch",false,this::manualTest);
  action(d,"View diagnostic logs",false,()->report("Diagnostic logs",prefs.getString("diagnostics","No events yet")));
  action(d,"Battery & session statistics",false,()->report("Session statistics",SessionStats.describe(this)));
  section(l,"Device settings");LinearLayout system=card(l);
  action(system,"Digital assistant settings",false,()->open(Settings.ACTION_VOICE_INPUT_SETTINGS));action(system,"Battery optimization settings",false,()->open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));action(system,"Open ChatGPT",false,()->openPackage("com.openai.chatgpt"));
  LinearLayout about=card(l);about.addView(label("About GPT Wake",17,text,true));caption(about,"Local wake detection. Authorized Shizuku assistant key 219. Test mode displays the last Vosk hypothesis in memory only. No audio or speech transcripts stored. No overlay or Accessibility Service. Shizuku may need restarting after a reboot.");
 }
 private boolean saveSettings(){
  if(enginePicker!=null)selectedEngine=EngineChoice.IDS[enginePicker.getSelectedItemPosition()>=0?enginePicker.getSelectedItemPosition():0];
  String q=phrase.getText().toString().trim();if(PhraseMatcher.normalize(q).isEmpty()){show(1);phrase.setError("Enter a wake phrase");return false;}
  prefs.edit().putString("phrase",q).putInt("grace_seconds",cooldown.getProgress()+10).putBoolean("eco",eco.isChecked()).putBoolean("vosk","vosk".equals(selectedEngine)).putString("wake_engine",selectedEngine).putFloat("threshold_oww",owwThreshold).putFloat("threshold_sherpa",sherpaThreshold).putBoolean("pause_screen",pauseScreen.isChecked()).putString("aliases",aliases.getText().toString()).putString("recognition_language",language.getText().toString().trim()).putBoolean("final_only",finalOnly.isChecked()).apply();return true;
 }
 private void start(boolean t){
  test=t;if(!saveSettings())return;
  if("android".equals(selectedEngine)&&!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){toast("Android on-device recognition is unavailable.");return;}
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1);return;}
  try{assistant.cancel();startForegroundService(new Intent(this,WakeService.class).putExtra("test",test));starting=true;show(0);handler.postDelayed(()->{starting=false;refresh();},1800);}
  catch(Exception e){starting=false;toast("Could not start: "+e.getClass().getSimpleName());}
 }
 private void stopListening(){starting=false;assistant.cancel();stopService(new Intent(this,WakeService.class));refresh();}
 private void manualTest(){
  stopListening();handler.postDelayed(()->{Diagnostics.log(this,"Manual test: "+AssistantLauncher.status());assistant.launch((sent,detail)->{Diagnostics.log(this,detail);toast(sent?"Assistant key sent; verify voice UI":detail);refresh();});},750);
 }
 private void notifications(){Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());try{startActivity(i);}catch(ActivityNotFoundException e){open(Settings.ACTION_SETTINGS);}}
 private void report(String name,String value){new AlertDialog.Builder(this).setTitle(name).setMessage(value).setPositiveButton("Close",null).setNeutralButton("Copy",(d,w)->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(name,value))).show();}
 private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
 private void open(String a){try{startActivity(new Intent(a));}catch(Exception e){toast("Setting unavailable");}}
 private void openPackage(String pkg){Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)startActivity(i);else toast("Application unavailable");}
 private void authorize(){try{if(!Shizuku.pingBinder()){toast("Start Shizuku first");return;}if(Shizuku.isPreV11()){toast("Update Shizuku");return;}if(AssistantLauncher.ready()){refresh();return;}if(Shizuku.shouldShowRequestPermissionRationale()){toast("Enable GPT Wake in Shizuku authorized applications");return;}Shizuku.requestPermission(42);}catch(RuntimeException e){toast("Shizuku unavailable");}}
 private void refresh(){
  if(listenerTitle==null||prefs==null)return;
  boolean running=WakeService.running,ready=AssistantLauncher.ready();if(running)starting=false;
  String state=running?prefs.getString("service_status","Starting listener"):(starting?"Starting listener":"Stopped");
  listenerTitle.setText(running?(state.startsWith("Listening")?"Listening":"Listener active"):(starting?"Starting…":"Stopped"));
  listenerDetail.setText(state+(WakeService.testing?"\nTest mode — no assistant launch"+(WakeService.testHeard.isEmpty()?"":"\nLast heard: "+WakeService.testHeard):""));primary.setText(running||starting?"Stop listening":"Start listening");
  String activePhrase=running?prefs.getString("active_phrase",prefs.getString("phrase","Hey Jarvis")):prefs.getString("phrase","Hey Jarvis");phraseSummary.setText(activePhrase);
  engineSummary.setText(running?prefs.getString("active_engine","Android on-device"):EngineChoice.label(EngineChoice.get(prefs)));
  String currentEngine=running?prefs.getString("active_engine",""):"";
  scoreView.setText(currentEngine.startsWith("openWakeWord")?(Float.isNaN(WakeService.wakeScore)?"Model score: waiting":String.format(java.util.Locale.US,"Model score: %.3f   Peak: %.3f",WakeService.wakeScore,WakeService.peakScore)):currentEngine.startsWith("Sherpa")?"KWS detection state • continuous confidence unavailable":"");
  scoreView.setVisibility(scoreView.length()==0?View.GONE:View.VISIBLE);
  connection.setText(ready?"Shizuku authorized":"Shizuku needs attention");connection.setTextColor(ready?accent:text);
  permissionSummary.setText(AssistantLauncher.status()+"\nMicrophone: "+(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED?"Allowed":"Not granted"));
  boolean alerts=WakeSettings.fallbackNotifications(prefs);boolean enabled=getSystemService(NotificationManager.class).areNotificationsEnabled();
  notificationSummary.setText((alerts?"Failure alerts on":"Silent mode • failure alerts off")+"\nAndroid notifications: "+(enabled?"Allowed":"Disabled"));
  diagnosticStatus.setText("Listener: "+state+"\nShizuku: "+AssistantLauncher.status()+"\nAndroid recognizer: "+(SpeechRecognizer.isOnDeviceRecognitionAvailable(this)?"Available":"Unavailable"));
 }
 @Override protected void onResume(){super.onResume();handler.removeCallbacks(tick);handler.post(tick);}
 @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
 @Override protected void onSaveInstanceState(Bundle b){b.putInt("tab",selected);super.onSaveInstanceState(b);}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==2){if(g.length==0||g[0]!=PackageManager.PERMISSION_GRANTED){fallbackNotifications.setChecked(false);toast("Notifications denied. Listening still works.");}refresh();return;}if(r==1&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)start(test);else if(r==1)toast("Microphone permission denied.");}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);assistant.cancel();Shizuku.removeRequestPermissionResultListener(permissionListener);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);super.onDestroy();}
}
