package com.gptwake.app;
import android.content.Context;
import android.util.Log;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
final class Diagnostics {
 static synchronized void log(Context context,String msg){
  Log.i("GPTWake",msg);
  android.content.SharedPreferences p=context.getSharedPreferences("wake",0);
  String s=p.getString("diagnostics","")+new SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+" "+msg+"\n";
  p.edit().putString("diagnostics",s.substring(Math.max(0,s.length()-12000))).apply();
 }
}
