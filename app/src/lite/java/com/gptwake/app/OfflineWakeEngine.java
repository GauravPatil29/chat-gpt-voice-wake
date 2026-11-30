package com.gptwake.app;
import android.content.Context;
final class OfflineWakeEngine {
 interface Events { void ready(); void detected(); void failed(String detail); void heard(String text); }
 private final Events events;
 OfflineWakeEngine(Context c,PhraseMatcher matcher,boolean finalOnly,Events events){this.events=events;}
 void start(){events.failed("Offline engine not bundled in lite build");}
 void close(){}
}
