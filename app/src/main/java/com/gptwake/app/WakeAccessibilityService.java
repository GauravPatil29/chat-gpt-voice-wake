package com.gptwake.app;
import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
public class WakeAccessibilityService extends AccessibilityService {
 private static WakeAccessibilityService instance;
 @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
 public static boolean connected(){return instance!=null;}
 public static boolean launch(Intent intent){
  if(instance==null)return false;
  // Prefer the public assistant activity intent, scoped to ChatGPT.
  // The privileged voice interaction session API is not available to third-party apps.
  Intent assist=new Intent(Intent.ACTION_ASSIST).setPackage("com.openai.chatgpt").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  android.content.pm.ResolveInfo resolved=instance.getPackageManager().resolveActivity(assist,0);
  if(resolved!=null&&resolved.activityInfo!=null&&resolved.activityInfo.exported){
   try{instance.startActivity(assist);android.util.Log.i("GPTWake","Assistant activity requested");return true;}
   catch(RuntimeException e){android.util.Log.w("GPTWake","Assistant activity unavailable",e);}
  }
  return launchFallback(intent);
 }
 private static boolean launchFallback(Intent intent){
  if(instance==null)return false;
  try{instance.startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}
  catch(RuntimeException e){android.util.Log.w("GPTWake","Accessibility launch failed",e);return false;}
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent event){}
 @Override public void onInterrupt(){}
 @Override public boolean onUnbind(Intent intent){if(instance==this)instance=null;return super.onUnbind(intent);}
 @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
}