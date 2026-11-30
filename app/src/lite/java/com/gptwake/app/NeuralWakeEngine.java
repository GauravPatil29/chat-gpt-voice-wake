package com.gptwake.app;
import android.content.Context;
final class NeuralWakeEngine {
 interface Events {void ready();void detected();void failed(String detail);void score(float value);}
 private final Events events;
 NeuralWakeEngine(Context c,String e,String p,float t,Events cb){events=cb;}
 void start(){events.failed("Neural models not included in Lite");}
 void close(){}
}
