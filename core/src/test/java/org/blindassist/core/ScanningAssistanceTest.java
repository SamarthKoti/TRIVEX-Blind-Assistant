package org.blindassist.core;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScanningAssistanceTest {
    private SceneState scene(long now,long id,String label,Direction direction) {
        TrackedObject t=track(now,id,label,direction);
        return new SceneState(now,true,Collections.singletonList(new SceneState.ObjectState(t,
            SceneState.Motion.UNKNOWN,SceneState.Depth.unknown(now),SceneState.Risk.MEDIUM,direction==Direction.CENTER)),new EnumMap<>(Direction.class));
    }
    private TrackedObject track(long now,long id,String label,Direction direction) {
        return new TrackedObject(id,new Detection(label,.95f,new Box(.4f,.2f,.6f,.9f)),direction,4,now);
    }
    private static class Flow {
        final CameraSpeechQuietPolicy quiet=new CameraSpeechQuietPolicy();
        boolean accept=true,busy,narrationReady;long local,gemini;int count;String text;AlertPriority priority;
        final CameraWarningSpeechPolicy.Speaker speaker=(s,p)->{if(!accept)return false;text=s;priority=p;count++;return true;};
        boolean warn(SceneState s,long now) {
            boolean ok=CameraWarningSpeechPolicy.deliver(new NavigationGuidance().evaluate(s,now,true),s,now,busy,local,gemini,quiet,speaker);
            if(ok)local=now;return ok;
        }
        boolean advice(SceneState s,long now) {
            boolean ok=quiet.deliverScanAdvice(s,now,busy,narrationReady,local,gemini,speaker);
            if(ok)local=now;return ok;
        }
    }
    @Test public void centerCautionThenInformationAfterPause() {
        Flow f=new Flow();assertTrue(f.warn(scene(20000,1,"chair",Direction.CENTER),20000));
        assertEquals("Chair near the center. Stop and rescan.",f.text);assertEquals(AlertPriority.CAUTION,f.priority);
        assertFalse(f.advice(scene(28000,1,"chair",Direction.CENTER),28000));
        assertTrue(f.advice(scene(28001,1,"chair",Direction.CENTER),28001));
        assertEquals(CameraSpeechQuietPolicy.SCAN_ADVICE,f.text);assertEquals(AlertPriority.INFO,f.priority);
    }
    @Test public void busyRejectedAndReadyGeminiNeverConsumeAdvice() {
        Flow f=new Flow();f.warn(scene(20000,1,"chair",Direction.CENTER),20000);
        f.busy=true;assertFalse(f.advice(scene(29000,1,"chair",Direction.CENTER),29000));
        f.busy=false;f.narrationReady=true;assertFalse(f.advice(scene(29100,1,"chair",Direction.CENTER),29100));
        f.narrationReady=false;f.accept=false;assertFalse(f.advice(scene(29200,1,"chair",Direction.CENTER),29200));
        f.accept=true;assertTrue(f.advice(scene(29300,1,"chair",Direction.CENTER),29300));
    }
    @Test public void repeatAdviceAndIdHandoffRemainSuppressed() {
        Flow f=new Flow();f.warn(scene(20000,1,"chair",Direction.CENTER),20000);
        assertTrue(f.advice(scene(29000,1,"chair",Direction.CENTER),29000));
        assertFalse(f.warn(scene(29100,2,"chair",Direction.CENTER),29100));
        assertFalse(f.advice(scene(39000,2,"chair",Direction.CENTER),39000));
        // A reminder for the same surviving episode does not rearm advice.
        for(long now=40000;now<=110000;now+=10000)f.warn(scene(now,2,"chair",Direction.CENTER),now);
        assertFalse(f.advice(scene(119000,2,"chair",Direction.CENTER),119000));
    }
    @Test public void newHazardOverridesAdviceAndNarrationEvenIfFirstTtsRejects() {
        Flow f=new Flow();f.warn(scene(20000,1,"chair",Direction.CENTER),20000);
        SceneState person=scene(29000,2,"person",Direction.CENTER);
        f.accept=false;assertFalse(f.warn(person,29000));assertFalse(f.advice(person,29000));
        f.accept=true;f.busy=true;assertTrue(f.warn(scene(29100,2,"person",Direction.CENTER),29100));
        assertEquals("Person near the center. Stop and rescan.",f.text);
        assertFalse(f.advice(scene(29200,2,"person",Direction.CENTER),29200));
    }
    @Test public void rejectedCautionDoesNotScheduleAdviceOrConsumeWarning() {
        Flow f=new Flow();f.accept=false;assertFalse(f.warn(scene(20000,1,"chair",Direction.CENTER),20000));
        f.accept=true;assertFalse(f.advice(scene(29000,1,"chair",Direction.CENTER),29000));
        assertTrue(f.warn(scene(29100,1,"chair",Direction.CENTER),29100));
    }
    @Test public void bothSideStreamsUseSameInformationalTextAndDeduplication() {
        for(Direction d:new Direction[]{Direction.LEFT,Direction.RIGHT}) {
            Flow f=new Flow();assertTrue(f.warn(scene(20000,1,"chair",d),20000));
            assertEquals("Chair on the "+(d==Direction.LEFT?"left":"right")+" of the camera view.",f.text);
            assertEquals(AlertPriority.INFO,f.priority);
            assertFalse(CameraWarningSpeechPolicy.deliverObservation(track(29001,1,"chair",d),29001,false,f.local,0,f.quiet,f.speaker));
            Flow moving=new Flow();assertTrue(CameraWarningSpeechPolicy.deliverObservation(track(20000,1,"chair",d),20000,false,0,0,moving.quiet,moving.speaker));
            assertFalse(moving.warn(scene(29001,1,"chair",d),29001));
            assertFalse(moving.advice(scene(30000,1,"chair",d),30000));
        }
    }
    @Test public void movingObjectsYieldToBusyTtsAndGeminiPauseAndRetryRejection() {
        Flow f=new Flow();TrackedObject t=track(20000,1,"dining table",Direction.LEFT);
        assertFalse(CameraWarningSpeechPolicy.deliverObservation(t,20000,true,0,0,f.quiet,f.speaker));
        assertFalse(CameraWarningSpeechPolicy.deliverObservation(t,20000,false,0,15000,f.quiet,f.speaker));
        f.accept=false;assertFalse(CameraWarningSpeechPolicy.deliverObservation(t,20000,false,0,0,f.quiet,f.speaker));
        f.accept=true;assertTrue(CameraWarningSpeechPolicy.deliverObservation(t,20000,false,0,0,f.quiet,f.speaker));
        assertEquals("Dining table on the left of the camera view.",f.text);assertEquals(AlertPriority.INFO,f.priority);
    }
    @Test public void geminiSpacingRemainsUnchanged() {
        Flow f=new Flow();f.warn(scene(20000,1,"chair",Direction.CENTER),20000);
        SceneContextQueue q=new SceneContextQueue();String description="A person stands beside a table.";
        assertTrue(q.offer(description,20000,20000,"",0));
        assertNull(q.ready(22499,true,f.local,"",0));
        assertEquals(description,q.ready(22500,true,f.local,"",0));
        assertNull(q.ready(23999,true,f.local,"Earlier description.",19000));
        assertEquals(description,q.ready(24000,true,f.local,"Earlier description.",19000));
        f.gemini=25000;assertFalse(f.advice(scene(35000,1,"chair",Direction.CENTER),35000));
        assertTrue(f.advice(scene(35001,1,"chair",Direction.CENTER),35001));
    }
    @Test public void missingClearanceNeverBecomesWalkingAdviceAndStaleAdviceExpires() {
        Flow f=new Flow();SceneState s=scene(20000,1,"chair",Direction.CENTER);
        for(GroundSpaceAnalysis.Region r:s.groundRegions.values())assertEquals(GroundSpaceAnalysis.State.UNKNOWN,r.state);
        f.warn(s,20000);
        assertFalse(f.advice(s,29000)); // stale frame
        assertTrue(f.advice(scene(29100,1,"chair",Direction.CENTER),29100));
        assertEquals("While standing still, scan left and right with your camera.",f.text);
        Flow expired=new Flow();expired.warn(s,20000);
        assertFalse(expired.advice(scene(50001,1,"chair",Direction.CENTER),50001));
        assertFalse(new Flow().advice(new SceneState(20000,true,Collections.emptyList(),new EnumMap<>(Direction.class)),20000));
    }
    @Test public void cameraRestartClearsPendingAndDeliveredScanningState() {
        Flow f=new Flow();f.warn(scene(20000,1,"chair",Direction.CENTER),20000);
        f.quiet.reset();f.local=0;
        assertFalse(f.advice(scene(29000,1,"chair",Direction.CENTER),29000));
        f.warn(scene(30000,1,"chair",Direction.CENTER),30000);assertTrue(f.advice(scene(39000,1,"chair",Direction.CENTER),39000));
        f.quiet.reset();f.local=0;
        f.warn(scene(40000,1,"chair",Direction.CENTER),40000);assertTrue(f.advice(scene(49000,1,"chair",Direction.CENTER),49000));
    }
}
