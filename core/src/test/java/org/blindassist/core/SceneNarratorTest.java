package org.blindassist.core;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class SceneNarratorTest {
 private TrackedObject object(long time) { return new TrackedObject(1,new Detection("person",.9f,new Box(.2f,.2f,.7f,.8f)),Direction.CENTER,2,time); }
 @Test public void retriesWhenSpeechWasNotAccepted() { SceneNarrator n=new SceneNarrator();assertNotNull(n.propose(Arrays.asList(object(100)),100,"en"));assertNotNull(n.propose(Arrays.asList(object(200)),200,"en")); }
 @Test public void leavesTimeForCommandsAndSuppressesRepeats() { SceneNarrator n=new SceneNarrator();n.propose(Arrays.asList(object(100)),100,"en");n.accept(100);assertNull(n.propose(Arrays.asList(object(200)),200,"en"));assertNull(n.propose(Arrays.asList(object(8000)),8000,"en"));assertNotNull(n.propose(Arrays.asList(object(19000)),19000,"en")); }
 @Test public void staleObjectsNeverBecomeDescriptions() { SceneNarrator n=new SceneNarrator();assertNull(n.propose(Arrays.asList(object(0)),1000,"en"));assertEquals(LanguageText.empty("en"),n.propose(Arrays.asList(object(0)),4000,"en")); }
 @Test public void emptyResultIsNotAnnouncedEveryFrame() { SceneNarrator n=new SceneNarrator();n.propose(Collections.emptyList(),0,"en");assertNotNull(n.propose(Collections.emptyList(),3000,"en"));n.accept(3000);assertNull(n.propose(Collections.emptyList(),30000,"en")); }
 @Test public void resetAllowsFreshSession() { SceneNarrator n=new SceneNarrator();n.propose(Arrays.asList(object(0)),0,"en");n.accept(0);n.reset();assertNotNull(n.propose(Arrays.asList(object(100)),100,"en")); }
}
