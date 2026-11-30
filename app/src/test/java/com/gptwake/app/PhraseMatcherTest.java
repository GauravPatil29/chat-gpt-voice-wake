package com.gptwake.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class PhraseMatcherTest {
 @Test public void primaryAndAliases(){PhraseMatcher m=new PhraseMatcher("Hey Jarvis","hey jar ves;hey jervis");assertTrue(m.matches("HEY, Jarvis!"));assertTrue(m.matches("hey jar ves"));assertTrue(m.matches("please hey jervis now"));assertFalse(m.matches("hey jarvison"));assertFalse(m.matches("jarvis"));assertFalse(m.matches(""));assertFalse(m.matches(null));}
 @Test public void offlineDefaultName(){PhraseMatcher m=PhraseMatcher.offline("Hey Jarvis","");assertTrue(m.matches("hey jervis"));assertTrue(m.matches("hey jar ves"));assertFalse(m.matches("hey"));assertFalse(m.matches("jarvis"));assertFalse(m.matches("hey jar"));assertFalse(m.matches("hey service"));assertFalse(PhraseMatcher.offline("hello computer","").matches("hey jervis"));assertFalse(new PhraseMatcher("Hey Jarvis","").matches("hey jervis"));}
 @Test public void noEmptyMatch(){assertFalse(new PhraseMatcher(""," , ; ").matches("hello"));}
 @Test public void unicode(){assertTrue(new PhraseMatcher("हे जार्विस","").matches("हे जार्विस!"));assertTrue(new PhraseMatcher("Hey Jarvis","").matches("Ｈｅｙ Jarvis"));}
}
