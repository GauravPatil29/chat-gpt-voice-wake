package com.gptwake.app;
import android.content.SharedPreferences;
final class EngineChoice {
 static final String[] IDS={"android","oww","sherpa","vosk"};
 static final String[] LABELS={"Android on-device","openWakeWord — Hey Jarvis","Sherpa-ONNX KWS","Vosk legacy"};
 static String get(SharedPreferences p){if(!BuildConfig.OFFLINE_ENGINE)return "android";String id=p.getString("wake_engine",p.getBoolean("vosk",false)?"vosk":"android");for(String v:IDS)if(v.equals(id))return id;return "android";}
 static int index(String id){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return i;return 0;}
 static String label(String id){return LABELS[index(id)];}
 static boolean neural(String id){return "oww".equals(id)||"sherpa".equals(id);}
 static float threshold(SharedPreferences p,String id){return Math.max(.05f,Math.min(.95f,p.getFloat("threshold_"+id,"sherpa".equals(id)?.25f:.5f)));}
}
