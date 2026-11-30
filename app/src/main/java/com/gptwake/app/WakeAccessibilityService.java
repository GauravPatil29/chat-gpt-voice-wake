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
  try{instance.startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));return true;}
  catch(RuntimeException e){android.util.Log.w("GPTWake","Accessibility launch failed",e);return false;}
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent event){}
 @Override public void onInterrupt(){}
 @Override public boolean onUnbind(Intent intent){if(instance==this)instance=null;return super.onUnbind(intent);}
 @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
}