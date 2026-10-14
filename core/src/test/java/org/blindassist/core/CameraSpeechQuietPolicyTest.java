package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public final class CameraSpeechQuietPolicyTest {
    private static final String UNCLEAR=NavigationGuidance.UNCLEAR;
    private static final String OBSTACLE="Obstacle ahead. Stop and rescan.";
    @Test public void stationaryWarningsDoNotAlternateEveryFewSeconds(){
        CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
        assertTrue(p.maySpeakWarning(UNCLEAR,null,1000));p.warningSpoken(UNCLEAR,null,1000);
        assertFalse(p.maySpeakWarning(UNCLEAR,null,18000));
        assertTrue(p.maySpeakWarning(OBSTACLE,null,20000));p.warningSpoken(OBSTACLE,null,20000);
        assertFalse(p.maySpeakWarning(UNCLEAR,null,24000));
        assertFalse(p.maySpeakWarning(OBSTACLE,null,37000));
        assertTrue(p.maySpeakWarning(UNCLEAR,null,111000));
    }
    @Test public void differentConfirmedObjectCausesPromptWarning(){
        CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
        SceneState chair=central("chair",1000),bed=central("bed",4000);
        p.warningSpoken(OBSTACLE,chair,1000);
        assertTrue(p.maySpeakWarning(OBSTACLE,bed,4000));
        p.warningSpoken(OBSTACLE,bed,4000);
        assertFalse(p.maySpeakWarning(OBSTACLE,central("bed",7000),7000));
    }
    @Test public void reorderedConfirmedTracksRemainQuiet(){
        CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
        SceneState first=twoObjects(1000,false),reordered=twoObjects(4000,true);
        p.warningSpoken(OBSTACLE,first,1000);
        assertFalse(p.maySpeakWarning(OBSTACLE,reordered,4000));
    }
    private static SceneState twoObjects(long now,boolean reverse) {
        List<SceneState.ObjectState> objects=new ArrayList<>();
        for(String label:new String[]{"chair","bed"}) {
            Detection d=new Detection(label,.95f,new Box(.35f,.15f,.65f,.85f));
            TrackedObject t=new TrackedObject(1,d,Direction.CENTER,4,now);
            objects.add(new SceneState.ObjectState(t,SceneState.Motion.STATIONARY,
                SceneState.Depth.unknown(now),SceneState.Risk.MEDIUM,true));
        }
        if(reverse)Collections.reverse(objects);
        return new SceneState(now,true,objects,new EnumMap<>(Direction.class));
    }
    @Test public void movementAllowsReevaluationWithoutWaitingNinetySeconds(){
        CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();p.warningSpoken(UNCLEAR,null,1000);
        p.observeMotion(true,6000);
        assertTrue(p.maySpeakWarning(UNCLEAR,null,6100));
        assertFalse(p.maySpeakWarning(UNCLEAR,null,9200));
    }
    @Test public void objectsRepeatOnlyAfterLongPauseOrMotion(){
        CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
        assertTrue(p.maySpeakObject("Chair ahead.",1000));p.objectSpoken("Chair ahead.",1000);
        assertFalse(p.maySpeakObject("Chair ahead.",17000));
        assertTrue(p.maySpeakObject("Bed on the left.",20000));
        p.observeMotion(true,22000);
        assertTrue(p.maySpeakObject("Chair ahead.",23000));
        p.reset();assertTrue(p.maySpeakObject("Chair ahead.",24000));
    }
    @Test public void noWarningWhenEmpty(){
        assertFalse(new CameraSpeechQuietPolicy().maySpeakWarning("",null,100));
    }
    private static SceneState central(String label,long now) {
        Detection d=new Detection(label,.95f,new Box(.38f,.15f,.65f,.85f));
        TrackedObject t=new TrackedObject(1,d,Direction.CENTER,4,now);
        SceneState.ObjectState o=new SceneState.ObjectState(t,SceneState.Motion.STATIONARY,
            SceneState.Depth.unknown(now),SceneState.Risk.MEDIUM,true);
        return new SceneState(now,true,Collections.singletonList(o),new EnumMap<>(Direction.class));
    }
}
