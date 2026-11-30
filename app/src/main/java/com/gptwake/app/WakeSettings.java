package com.gptwake.app;
import android.content.SharedPreferences;
final class WakeSettings {
 static int grace(SharedPreferences p){return Math.max(10,Math.min(180,p.getInt("grace_seconds",30)));}
 static boolean eco(SharedPreferences p){return p.getBoolean("eco",false);}
 static boolean fallbackNotifications(SharedPreferences p){return p.getBoolean("fallback_notifications",false);}
 static boolean vosk(SharedPreferences p){return p.getBoolean("vosk",false);}
}
