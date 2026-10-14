package org.blindassist.core;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercises the same assessment -> delivery -> accepted-TTS path used by MainActivity. */
public class NavigationDeliveryIntegrationTest {
    private static final class Flow {
        final NavigationGuidance navigation=new NavigationGuidance();
        final CameraSpeechQuietPolicy quiet=new CameraSpeechQuietPolicy();
        boolean busy,accept=true;
        long lastLocal,lastGemini;
        int attempts,accepted;
        AlertPriority priority;
        String spoken;
        boolean frame(SceneState scene,long now) {
            String message=navigation.evaluate(scene,now,true);
            boolean delivered=CameraWarningSpeechPolicy.deliver(message,scene,now,busy,
                lastLocal,lastGemini,quiet,(text,level)->{
                    attempts++;priority=level;
                    if(accept){accepted++;spoken=text;}
                    return accept;
                });
            if(delivered)lastLocal=now;
            return delivered;
        }
    }
    private TrackedObject track(long id,String label,Direction direction,long now,float x) {
        return new TrackedObject(id,new Detection(label,.95f,new Box(x,.2f,x+.15f,.9f)),direction,4,now);
    }
    private SceneState scene(long now,TrackedObject... tracks) {
        List<SceneState.ObjectState> objects=new ArrayList<>();
        for(TrackedObject t:tracks)objects.add(new SceneState.ObjectState(t,SceneState.Motion.UNKNOWN,
            SceneState.Depth.unknown(now),SceneState.Risk.IGNORE,t.direction==Direction.CENTER));
        return new SceneState(now,true,objects,new EnumMap<>(Direction.class));
    }
    private SceneState center(long now,long id,String label) {
        return scene(now,track(id,label,Direction.CENTER,now,.4f));
    }
    @Test public void rejectedTtsRetriesNextFreshFrameAndOnlyAcceptanceStartsQuietPeriod() {
        Flow f=new Flow();f.accept=false;
        assertFalse(f.frame(center(1000,1,"chair"),1000));assertEquals(0,f.lastLocal);
        f.accept=true;
        assertTrue(f.frame(center(1100,1,"chair"),1100));assertEquals(1100,f.lastLocal);
        assertFalse(f.frame(center(1200,1,"chair"),1200));assertEquals(2,f.attempts);
    }
    @Test public void busyUncertaintyDoesNotConsumeCooldown() {
        Flow f=new Flow();f.busy=true;
        assertFalse(f.frame(null,20000));assertEquals(0,f.attempts);
        f.busy=false;
        assertTrue(f.frame(null,20100));assertEquals(NavigationGuidance.UNCLEAR,f.spoken);
    }
    @Test public void quietSuppressionDoesNotExtendAcceptedDeliveryTimer() {
        Flow f=new Flow();assertTrue(f.frame(center(1000,1,"chair"),1000));
        assertFalse(f.frame(center(90000,1,"chair"),90000));
        assertTrue(f.frame(center(91000,1,"chair"),91000));
    }
    @Test public void newCenterHazardBypassesOldThreeSecondGateEvenDuringNarration() {
        Flow f=new Flow();assertTrue(f.frame(center(1000,1,"chair"),1000));f.busy=true;
        assertTrue(f.frame(center(2100,2,"person"),2100));
        assertEquals(AlertPriority.CAUTION,f.priority);
        assertEquals("Person near the center. Stop and rescan.",f.spoken);
    }
    @Test public void boundedNewHazardDeferralRetriesWithoutConsumingItsDelivery() {
        Flow f=new Flow();assertTrue(f.frame(center(1000,1,"chair"),1000));
        assertFalse(f.frame(center(1500,2,"person"),1500));
        assertTrue(f.frame(center(2000,2,"person"),2000));
        assertFalse(f.frame(center(2100,3,"car"),2100));
        assertTrue(f.frame(center(3000,3,"car"),3000));
    }
    @Test public void overlappingIdChurnIsOneEpisodeNotAnAnnouncementFlood() {
        Flow f=new Flow();
        for(int i=0;i<100;i++){
            long now=1000+i*100;
            boolean delivered=f.frame(center(now,i+1,"chair"),now);
            assertEquals(i==0,delivered);
        }
        assertEquals(1,f.accepted);
    }
    @Test public void simultaneousSameClassTracksRemainDistinctEvenWhenBoxesOverlap() {
        Flow f=new Flow();assertTrue(f.frame(center(1000,1,"chair"),1000));
        long now=2100;
        assertTrue(f.frame(scene(now,track(1,"chair",Direction.CENTER,now,.4f),
            track(2,"chair",Direction.CENTER,now,.42f)),now));
        assertEquals(2,f.accepted);
    }
    @Test public void spatiallyDistinctReplacementIsNewDespiteSameWarningText() {
        Flow f=new Flow();assertTrue(f.frame(center(1000,1,"chair"),1000));
        assertTrue(f.frame(scene(2100,track(2,"chair",Direction.CENTER,2100,.6f)),2100));
        assertEquals(2,f.accepted);
    }
    @Test public void leftAndRightAreInformationAndWaitForGeminiAndLocalPauses() {
        for(Direction direction:new Direction[]{Direction.LEFT,Direction.RIGHT}) {
            Flow f=new Flow();f.busy=true;
            assertFalse(f.frame(scene(20000,track(1,"chair",direction,20000,0)),20000));
            f.busy=false;f.lastGemini=15000;
            assertFalse(f.frame(scene(20100,track(1,"chair",direction,20100,0)),20100));
            f.lastGemini=0;f.lastLocal=19000;
            assertFalse(f.frame(scene(20200,track(1,"chair",direction,20200,0)),20200));
            f.lastLocal=0;
            assertTrue(f.frame(scene(20300,track(1,"chair",direction,20300,0)),20300));
            assertEquals(AlertPriority.INFO,f.priority);
            assertEquals("Chair on the "+(direction==Direction.LEFT?"left":"right")+" of the camera view.",f.spoken);
            assertFalse(f.frame(scene(40000,track(1,"chair",direction,40000,0)),40000));
        }
    }
    @Test public void rejectedSideInfoRetriesAndDoesNotDelayCenterCaution() {
        Flow f=new Flow();f.accept=false;
        assertFalse(f.frame(scene(20000,track(1,"chair",Direction.LEFT,20000,0)),20000));
        f.accept=true;
        assertTrue(f.frame(scene(20100,track(1,"chair",Direction.LEFT,20100,0)),20100));
        f.busy=true;
        assertTrue(f.frame(center(20200,2,"person"),20200));
        assertEquals(AlertPriority.CAUTION,f.priority);
    }
    @Test public void centerWinsOverSideAndQueuedGeminiKeepsItsNaturalTextAndPause() {
        Flow f=new Flow();SceneContextQueue queue=new SceneContextQueue();
        String description="A person stands near a doorway.";
        assertTrue(queue.offer(description,20000,20000,"",0));
        assertTrue(f.frame(scene(20000,track(1,"person",Direction.CENTER,20000,.4f),
            track(2,"chair",Direction.RIGHT,20000,.8f)),20000));
        assertEquals("Person near the center. Stop and rescan.",f.spoken);
        assertFalse(f.frame(center(21000,1,"person"),21000));
        assertNull(queue.ready(22499,true,f.lastLocal,"",0));
        assertEquals(description,queue.ready(22500,true,f.lastLocal,"",0));
        assertNull(queue.ready(22500,true,f.lastLocal,"Another observation.",19000));
        assertEquals(description,queue.ready(24000,true,f.lastLocal,"Another observation.",19000));
    }
}
