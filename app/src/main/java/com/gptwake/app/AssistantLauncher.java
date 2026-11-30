package com.gptwake.app;

import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import rikka.shizuku.Shizuku;

/** One bounded request per wake, explicitly authorized by Shizuku. Main-thread API. */
final class AssistantLauncher {
 interface Result { void done(boolean sent,String detail); }
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Context context;
 private final Shizuku.UserServiceArgs args;
 private Result callback;
 private boolean bound;
 private int generation;
 private ServiceConnection connection;
 AssistantLauncher(Context context){
  this.context=context.getApplicationContext();
  args=new Shizuku.UserServiceArgs(new ComponentName(this.context,AssistantKeyService.class))
    .daemon(false).processNameSuffix("assistant_keys").version(6);
 }
 static boolean ready(){
  try{return Shizuku.pingBinder()&&!Shizuku.isPreV11()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
  catch(RuntimeException e){return false;}
 }
 static String status(){
  try{
   if(!Shizuku.pingBinder())return "Not running / binder unavailable";
   if(Shizuku.isPreV11())return "Unsupported Shizuku version";
   if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED)return "Authorization required";
   return "Authorized (UID "+Shizuku.getUid()+")";
  }catch(RuntimeException e){return "Unavailable";}
 }
 void launch(Result result){
  cancel();
  if(!ready()){result.done(false,status());return;}
  callback=result;
  final int token=generation;
  connection=new ServiceConnection(){
   @Override public void onServiceConnected(ComponentName name,IBinder binder){
    handler.post(()->{
     if(token!=generation||callback==null)return;
     if(binder==null||!binder.pingBinder()){finish(token,false,"UserService binder unavailable");return;}
     Diagnostics.log(context,"UserService connected; dispatching KEYCODE_ASSIST 219");
     IAssistantKeys keys=IAssistantKeys.Stub.asInterface(binder);
     new Thread(()->{
      int exit=-1;String detail;
      try{exit=keys.sendAssistantKey();detail="KEYCODE_ASSIST exit="+exit;}
      catch(Exception e){detail="UserService error: "+e.getClass().getSimpleName();}
      final boolean sent=exit==0;final String message=detail;
      handler.post(()->finish(token,sent,message));
     },"assistant-key").start();
    });
   }
   @Override public void onServiceDisconnected(ComponentName name){handler.post(()->finish(token,false,"UserService disconnected"));}
  };
  try{
   bound=true;
   Shizuku.bindUserService(args,connection);
   handler.postDelayed(()->finish(token,false,"UserService request timed out"),12000);
  }catch(RuntimeException e){finish(token,false,"Bind failed: "+e.getClass().getSimpleName());}
 }
 private void finish(int token,boolean sent,String detail){
  if(token!=generation||callback==null)return;
  Result result=callback;cancel();result.done(sent,detail);
 }
 void cancel(){
  generation++;callback=null;handler.removeCallbacksAndMessages(null);
  ServiceConnection old=connection;connection=null;
  if(bound&&old!=null){bound=false;try{Shizuku.unbindUserService(args,old,true);}catch(RuntimeException ignored){}}
 }
}
