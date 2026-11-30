package com.gptwake.app;

import java.io.File;
import java.util.concurrent.TimeUnit;

/** Shizuku UserService. Deliberately exposes no caller-supplied command or arguments. */
public final class AssistantKeyService extends IAssistantKeys.Stub {
 @Override public synchronized int sendAssistantKey(){
  Process process=null;
  try{
   process=new ProcessBuilder("/system/bin/input","keyevent","219")
      .redirectErrorStream(true).redirectOutput(new File("/dev/null")).start();
   if(!process.waitFor(5,TimeUnit.SECONDS)){process.destroyForcibly();return -2;}
   return process.exitValue();
  }catch(InterruptedException e){Thread.currentThread().interrupt();return -3;}
   catch(Exception e){return -1;}
  finally{if(process!=null&&process.isAlive())process.destroyForcibly();}
 }
 @Override public void destroy(){System.exit(0);}
}
