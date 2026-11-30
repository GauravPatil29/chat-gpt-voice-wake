package com.gptwake.app;
import android.content.Context;
import android.os.BatteryManager;
import android.os.SystemClock;
import java.util.Locale;

/** Device-wide charge counter, not app-attributed energy. No permissions or audio stored. */
final class SessionStats {
 private final Context context;
 private final long start=SystemClock.elapsedRealtime();
 private final int chargeStart;
 private final boolean chargingStart;
 private final String engine;
 private final boolean eco;
 private long micStart=-1,micMillis;
 private int wakes,dispatches,failures,errors,fallbacks;
 SessionStats(Context c,String engine,boolean eco){context=c.getApplicationContext();this.engine=engine;this.eco=eco;BatteryManager b=context.getSystemService(BatteryManager.class);chargeStart=b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);chargingStart=b.isCharging();current=this;}
 private static SessionStats current;
 void mic(boolean on){long now=SystemClock.elapsedRealtime();if(on&&micStart<0)micStart=now;else if(!on&&micStart>=0){micMillis+=now-micStart;micStart=-1;}}
 void wake(){wakes++;}
 void dispatch(boolean sent){if(sent)dispatches++;else failures++;}
 void error(){errors++;}
 void fallback(){fallbacks++;}
 String report(){
  long elapsed=SystemClock.elapsedRealtime()-start, mic=micMillis+(micStart<0?0:SystemClock.elapsedRealtime()-micStart);
  BatteryManager b=context.getSystemService(BatteryManager.class);int end=b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
  String charge="Unavailable or charging";
  if(!chargingStart&&!b.isCharging()&&chargeStart!=Integer.MIN_VALUE&&end!=Integer.MIN_VALUE&&chargeStart>=end&&elapsed>=60000){
   double mah=(chargeStart-end)/1000.0;charge=String.format(Locale.ROOT,"%.1f mAh net device discharge (%.1f mAh/h)",mah,mah*3600000/elapsed);
  }
  return "Engine requested: "+engine+"\nBattery saver: "+eco+"\nSession: "+elapsed/60000+" min\nRecognition-ready time (approx): "+mic/1000+" sec\nWake matches: "+wakes+"\nSuccessful key dispatches: "+dispatches+"\nFailed dispatches: "+failures+"\nRecognition errors: "+errors+"\nOffline fallbacks: "+fallbacks+"\n"+charge+"\nDevice-wide reading includes all apps; compare under similar screen/network/charging conditions. Not app-specific battery consumption.";
 }
 void finish(){mic(false);context.getSharedPreferences("wake",0).edit().putString("last_stats",report()).apply();if(current==this)current=null;}
 static String describe(Context c){return current!=null?current.report():c.getSharedPreferences("wake",0).getString("last_stats","No completed listening session yet.");}
}
