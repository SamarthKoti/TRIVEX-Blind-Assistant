package org.blindassist.core;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class AwarenessEngineTest {
    private final Detection center = new Detection("chair",.9f,new Box(.25f,.2f,.75f,.9f));
    private final Detection left = new Detection("person",.9f,new Box(.05f,.2f,.25f,.7f));
    private List<Detection> list(Detection... detections) { return Arrays.asList(detections); }

    @Test public void twoFramesConfirmSpeech() {
        AwarenessEngine e = new AwarenessEngine();
        assertNull(e.update(list(center),0).announcement);
        AwarenessFrame f = e.update(list(center),100);
        assertEquals("Chair ahead.",f.announcement.text);
        assertEquals(AlertPriority.CAUTION,f.announcement.priority);
        assertEquals(2,f.objects.get(0).seenCount);
    }
    @Test public void emptyFrameRemovesCurrentObjectsAndConfirmation() {
        AwarenessEngine e = new AwarenessEngine();
        long id = e.update(list(center),0).objects.get(0).id;
        e.update(list(center),100);
        assertTrue(e.update(list(),200).objects.isEmpty());
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(200));
        AwarenessFrame f = e.update(list(center),300);
        assertEquals(id,f.objects.get(0).id);
        assertEquals(1,f.objects.get(0).seenCount);
        assertNull(f.announcement);
    }
    @Test public void expiredObjectGetsNewId() {
        AwarenessEngine e = new AwarenessEngine();
        long id = e.update(list(center),0).objects.get(0).id;
        assertNotEquals(id,e.update(list(center),1201).objects.get(0).id);
    }
    @Test public void overlappingObjectsMatchOneToOne() {
        AwarenessEngine e = new AwarenessEngine();
        Detection a = new Detection("chair",.9f,new Box(.15f,.2f,.55f,.8f));
        Detection b = new Detection("chair",.9f,new Box(.45f,.2f,.85f,.8f));
        AwarenessFrame first = e.update(list(a,b),0), second = e.update(list(b,a),100);
        assertEquals(first.objects.get(0).id,second.objects.get(1).id);
        assertEquals(first.objects.get(1).id,second.objects.get(0).id);
        assertNotEquals(second.objects.get(0).id,second.objects.get(1).id);
    }
    @Test public void differentLabelsCannotShareIdentity() {
        AwarenessEngine e = new AwarenessEngine();
        long id = e.update(list(center),0).objects.get(0).id;
        assertNotEquals(id,e.update(list(new Detection("person",.9f,center.box)),100).objects.get(0).id);
    }
    @Test public void centralObservationHasPriorityAndGlobalCooldown() {
        AwarenessEngine e = new AwarenessEngine();
        e.update(list(left,center),0);
        assertEquals("Chair ahead.",e.update(list(left,center),100).announcement.text);
        for (long t=200;t<=2500;t+=100) assertNull(e.update(list(left,center),t).announcement);
        assertEquals("Person on the left.",e.update(list(left,center),2600).announcement.text);
    }
    @Test public void repeatedSpeechIsSuppressed() {
        AwarenessEngine e = new AwarenessEngine();
        e.update(list(center),0); e.update(list(center),100);
        for (long t=200;t<=12000;t+=100) assertNull(e.update(list(center),t).announcement);
        assertNotNull(e.update(list(center),12100).announcement);
    }
    @Test public void directionChangeRequiresConfirmation() {
        AwarenessEngine e = new AwarenessEngine(0);
        Detection a = new Detection("chair",.9f,new Box(.1f,.2f,.5f,.9f));
        Detection b = new Detection("chair",.9f,new Box(.2f,.2f,.6f,.9f));
        long id = e.update(list(a),0).objects.get(0).id;
        e.update(list(a),100);
        assertNull(e.update(list(b),200).announcement);
        AwarenessFrame f = e.update(list(b),300);
        assertEquals(id,f.objects.get(0).id);
        assertEquals("Chair ahead.",f.announcement.text);
    }
    @Test public void oneFrameJitterDoesNotRepeatSpeech() {
        AwarenessEngine e = new AwarenessEngine(0);
        Detection a = new Detection("chair",.9f,new Box(.1f,.2f,.5f,.9f));
        Detection b = new Detection("chair",.9f,new Box(.2f,.2f,.6f,.9f));
        e.update(list(a),0); e.update(list(a),100);
        assertNull(e.update(list(b),200).announcement);
        assertNull(e.update(list(a),300).announcement);
        assertNull(e.update(list(a),400).announcement);
    }
    @Test public void invalidModelOutputsAreIgnored() {
        AwarenessEngine e = new AwarenessEngine();
        List<Detection> invalid = list(null,new Detection(null,.9f,center.box),
            new Detection(" ",.9f,center.box),new Detection("chair",Float.NaN,center.box),
            new Detection("chair",Float.POSITIVE_INFINITY,center.box),
            new Detection("chair",1.1f,center.box),new Detection("chair",.1f,center.box),
            new Detection("chair",.9f,null),new Detection("chair",.9f,new Box(-.1f,0,1,1)),
            new Detection("chair",.9f,new Box(0,0,Float.NaN,1)),
            new Detection("chair",.9f,new Box(.8f,0,.3f,1)));
        assertTrue(e.update(invalid,0).objects.isEmpty());
        assertNull(e.update(invalid,100).announcement);
    }
    @Test public void descriptionsRejectUnconfirmedAndStaleFrames() {
        AwarenessEngine e = new AwarenessEngine();
        e.update(list(center),100);
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(100));
        e.update(list(center),200);
        assertEquals("Chair ahead.",e.describe(900));
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(901));
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(199));
    }
    @Test public void resetForgetsOldObjectsAndCooldowns() {
        AwarenessEngine e = new AwarenessEngine();
        e.update(list(center),0); e.update(list(center),100); e.reset();
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(200));
        assertNull(e.update(list(left),200).announcement);
        assertNotNull(e.update(list(left),300).announcement);
    }
    @Test public void backwardsClockResetsConfirmation() {
        AwarenessEngine e = new AwarenessEngine();
        e.update(list(center),1000); e.update(list(center),1100);
        assertNull(e.update(list(left),0).announcement);
        assertEquals(AwarenessEngine.EMPTY_DESCRIPTION,e.describe(0));
        assertNotNull(e.update(list(left),100).announcement);
    }
    @Test public void boxIntersectionHandlesInvalidAndDisjointBoxes() {
        Box a = new Box(0,0,.5f,.5f);
        assertEquals(1f/3,a.iou(new Box(.25f,0,.75f,.5f)),.0001f);
        assertEquals(1,a.iou(a),0f);
        assertEquals(0,a.iou(new Box(.5f,.5f,1,1)),0f);
        assertEquals(0,a.iou(new Box(Float.NaN,0,1,1)),0f);
    }
    @Test public void frameSnapshotCannotBeMutated() {
        AwarenessFrame frame = new AwarenessEngine().update(list(center),0);
        assertThrows(UnsupportedOperationException.class,()->frame.objects.clear());
    }
}

