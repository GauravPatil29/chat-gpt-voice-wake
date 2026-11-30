package com.gptwake.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.*;
import android.os.Handler;
import android.os.Looper;
import ai.onnxruntime.*;
import com.k2fsa.sherpa.onnx.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.FloatBuffer;
import java.util.*;
import java.util.concurrent.*;

/** Only one microphone worker at a time; audio and model scores stay in memory. */
final class NeuralWakeEngine {
 interface Events {void ready();void detected();void failed(String detail);void score(float value);}
 private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Context context;private final String engine,phrase;private final float threshold;private final Events events;
 private volatile boolean closed;
 private final Object micLock=new Object();
 private AudioRecord mic;
 NeuralWakeEngine(Context c,String e,String p,float t,Events cb){context=c.getApplicationContext();engine=e;phrase=p;threshold=t;events=cb;}
 void start(){WORKER.execute(this::run);}
 private void post(Runnable r){main.post(()->{if(!closed)r.run();});}
 private byte[] asset(String path)throws IOException{try(InputStream in=context.getAssets().open(path);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[16384];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return out.toByteArray();}}
 @SuppressLint("MissingPermission") private void run(){
  Detector detector=null;boolean detected=false;String failure=null;
  try{
   if(closed)return;
   detector="oww".equals(engine)?new Oww():new Sherpa();
   synchronized(micLock){
    if(closed)return;
    if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException("Microphone permission missing");
    int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
    if(min<=0)throw new IOException("Microphone buffer unavailable");
    mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,5120));
    if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Microphone initialization failed");
    mic.startRecording();
    if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("Microphone not recording");
   }
   post(events::ready);short[] frame=new short[1280];int filled=0;
   while(!closed){
    int n=mic.read(frame,filled,frame.length-filled);
    if(n<=0){if(closed)break;throw new IOException("Microphone read: "+n);}
    filled+=n;if(filled<frame.length)continue;filled=0;
    if(detector.accept(frame)){detected=true;break;}
   }
  }catch(Exception|LinkageError e){failure=e.getClass().getSimpleName()+": "+e.getMessage();}
  finally{
   synchronized(micLock){if(mic!=null){try{mic.stop();}catch(RuntimeException ignored){}try{mic.release();}catch(RuntimeException ignored){}mic=null;}}
   if(detector!=null)try{detector.close();}catch(Exception|LinkageError ignored){}
  }
  if(detected)post(events::detected);else if(failure!=null){String msg=failure;post(()->events.failed(msg));}
 }
 void close(){closed=true;synchronized(micLock){if(mic!=null)try{mic.stop();}catch(RuntimeException ignored){}}}
 interface Detector extends AutoCloseable {boolean accept(short[] frame)throws Exception;void close()throws Exception;}
 private final class Oww implements Detector {
  final OrtEnvironment env=OrtEnvironment.getEnvironment();
  OrtSession mel,embed,word;final float[] overlap=new float[480];
  final ArrayDeque<float[]> mels=new ArrayDeque<>(),features=new ArrayDeque<>();
  int frames,streak;
  Oww()throws Exception{
   if(!"hey jarvis".equals(phrase))throw new IllegalArgumentException("openWakeWord supports Hey Jarvis only");
   try(OrtSession.SessionOptions opt=new OrtSession.SessionOptions()){
    opt.setIntraOpNumThreads(1);opt.setInterOpNumThreads(1);
    mel=env.createSession(asset("kws/oww/melspectrogram.onnx"),opt);
    embed=env.createSession(asset("kws/oww/embedding_model.onnx"),opt);
    word=env.createSession(asset("kws/oww/hey_jarvis_v0.1.onnx"),opt);
   }catch(Exception|LinkageError e){close();throw e;}
   for(int i=0;i<76;i++){float[] row=new float[32];Arrays.fill(row,1);mels.add(row);}
   for(int i=0;i<16;i++)features.add(new float[96]);
  }
  float[] infer(OrtSession session,float[] data,long...shape)throws Exception{
   try(OnnxTensor input=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),shape);
       OrtSession.Result result=session.run(Collections.singletonMap(session.getInputNames().iterator().next(),input))){
    FloatBuffer buf=((OnnxTensor)result.get(0)).getFloatBuffer();float[] out=new float[buf.remaining()];buf.get(out);return out;
   }
  }
  float[] flatten(ArrayDeque<float[]> rows,int dim){float[] out=new float[rows.size()*dim];int pos=0;for(float[] row:rows){System.arraycopy(row,0,out,pos,dim);pos+=dim;}return out;}
  public boolean accept(short[] pcm)throws Exception{
   float[] audio=new float[1760];System.arraycopy(overlap,0,audio,0,480);for(int i=0;i<pcm.length;i++)audio[i+480]=pcm[i];System.arraycopy(audio,1280,overlap,0,480);
   float[] melOut=infer(mel,audio,1,1760);if(melOut.length==0||melOut.length%32!=0)throw new IOException("Unexpected mel output");
   for(int i=0;i<melOut.length;i+=32){float[] row=new float[32];for(int j=0;j<32;j++)row[j]=melOut[i+j]/10f+2f;mels.add(row);if(mels.size()>76)mels.removeFirst();}
   float[] embedding=infer(embed,flatten(mels,32),1,76,32,1);if(embedding.length!=96)throw new IOException("Unexpected embedding output");
   features.add(embedding);features.removeFirst();float[] score=infer(word,flatten(features,96),1,16,96);if(score.length!=1||!Float.isFinite(score[0]))throw new IOException("Invalid wake score");
   float value=score[0];frames++;if(frames<16)return false;
   post(()->events.score(value));streak=value>=threshold?streak+1:0;return streak>=2;
  }
  public void close(){for(OrtSession s:new OrtSession[]{word,embed,mel})if(s!=null)try{s.close();}catch(Exception ignored){}}
 }
 private final class Sherpa implements Detector {
  KeywordSpotter spotter;OnlineStream stream;
  Sherpa()throws Exception{
   JSONObject phrases=new JSONObject(new String(asset("kws/sherpa/phrases.json"),java.nio.charset.StandardCharsets.UTF_8));
   if(!phrases.has(phrase))throw new IllegalArgumentException("Sherpa preset not bundled: "+phrase);
   String root="kws/sherpa/";
   KeywordSpotterConfig cfg=new KeywordSpotterConfig();
   OnlineModelConfig model=cfg.getModelConfig();model.setModelType("zipformer2");model.setTokens(root+"tokens.txt");model.setNumThreads(1);model.setProvider("cpu");
   OnlineTransducerModelConfig transducer=model.getTransducer();
   transducer.setEncoder(root+"encoder-epoch-12-avg-2-chunk-16-left-64.onnx");
   transducer.setDecoder(root+"decoder-epoch-12-avg-2-chunk-16-left-64.onnx");
   transducer.setJoiner(root+"joiner-epoch-12-avg-2-chunk-16-left-64.onnx");
   cfg.setKeywordsFile(root+"keyword-"+phrase.replace(" ","-")+".txt");cfg.setKeywordsThreshold(threshold);cfg.setKeywordsScore(1.5f);cfg.setNumTrailingBlanks(2);
   try{spotter=new KeywordSpotter(context.getAssets(),cfg);stream=spotter.createStream("");}
   catch(Exception|LinkageError e){close();throw e;}
  }
  public boolean accept(short[] pcm){float[] audio=new float[pcm.length];for(int i=0;i<pcm.length;i++)audio[i]=pcm[i]/32768f;stream.acceptWaveform(audio,16000);while(spotter.isReady(stream)){spotter.decode(stream);String hit=spotter.getResult(stream).getKeyword();if(hit!=null&&!hit.isEmpty()){spotter.reset(stream);if(phrase.equals(PhraseMatcher.normalize(hit)))return true;}}return false;}
  public void close(){if(stream!=null){stream.release();stream=null;}if(spotter!=null){spotter.release();spotter=null;}}
 }
}
