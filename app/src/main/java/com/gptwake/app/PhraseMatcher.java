package com.gptwake.app;
import java.util.*;
import java.text.Normalizer;
final class PhraseMatcher {
 private final Set<String> phrases=new LinkedHashSet<>();
 PhraseMatcher(String primary,String aliases){
  add(primary);if(aliases!=null)for(String alias:aliases.split("[,;\\n]"))add(alias);
 }
 static PhraseMatcher offline(String primary,String aliases){
  PhraseMatcher matcher=new PhraseMatcher(primary,aliases);
  // Narrow aliases only for the default name; never general fuzzy matching.
  if("hey jarvis".equals(normalize(primary))){matcher.add("hey jervis");matcher.add("hey jar ves");}
  return matcher;
 }
 private void add(String s){String n=normalize(s);if(!n.isEmpty())phrases.add(n);}
 static String normalize(String s){return s==null?"":Normalizer.normalize(s,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim();}
 boolean matches(String text){String n=" "+normalize(text)+" ";for(String p:phrases)if(n.contains(" "+p+" "))return true;return false;}
 boolean valid(){return !phrases.isEmpty();}
}
