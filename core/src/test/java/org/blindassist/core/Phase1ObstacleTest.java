package org.blindassist.core;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class Phase1ObstacleTest {
 private SceneState scene(long now,TrackedObject... tracks){
  List<SceneState.ObjectState> objects=new ArrayList<>();
  for(TrackedObject t:tracks)objects.add(new SceneState.ObjectState(t,SceneState.Motion.UNKNOWN,SceneState.Depth.unknown(now),SceneState.Risk.IGNORE,t.direction==Direction.CENTER));
  return new SceneState(now,true,objects,new EnumMap<>(Direction.class));
 }
 private TrackedObject track(long id,String label,Direction direction,long now){
  return new TrackedObject(id,new Detection(label,.95f,new Box(.4f,.2f,.6f,.9f)),direction,3,now);
 }
 @Test public void newSameClassAndDifferentClassPassBothSuppressionLayers(){
  NavigationGuidance n=new NavigationGuidance();CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
  for(int i=0;i<3;i++){
   long now=1000+i*3000;String label=i==2?"person":"chair";
   SceneState s=scene(now,track(i+1,label,Direction.CENTER,now));
   String warning=n.evaluate(s,now,true);
   assertEquals(i==2?"Person near the center. Stop and rescan.":"Chair near the center. Stop and rescan.",warning);
   assertTrue(p.maySpeakWarning(warning,s,now));p.warningSpoken(warning,s,now);
  }
 }
 @Test public void repeatedTrackAndReturnAfterAnotherTrackStayQuiet(){
  CameraSpeechQuietPolicy p=new CameraSpeechQuietPolicy();
  SceneState a=scene(1000,track(1,"chair",Direction.CENTER,1000));
  String warning=new NavigationGuidance().evaluate(a,1000,true);p.warningSpoken(warning,a,1000);
  SceneState b=scene(4000,track(2,"person",Direction.CENTER,4000));
  p.warningSpoken(new NavigationGuidance().evaluate(b,4000,true),b,4000);
  SceneState again=scene(17000,track(1,"chair",Direction.CENTER,17000));
  assertFalse(p.maySpeakWarning(warning,again,17000));
 }
 @Test public void centerWinsAndNewestEqualRiskTrackWinsRegardlessOfOrder(){
  NavigationGuidance n=new NavigationGuidance();
  SceneState s=scene(1000,track(9,"car",Direction.LEFT,1000),track(1,"chair",Direction.CENTER,1000));
  assertEquals("Chair near the center. Stop and rescan.",n.evaluate(s,1000,true));
  s=scene(4000,track(2,"person",Direction.CENTER,4000),track(1,"chair",Direction.CENTER,4000));
  assertEquals("Person near the center. Stop and rescan.",n.evaluate(s,4000,true));
 }
 @Test public void validatedHigherRiskWinsOverNewerTrack(){
  long now=1000;
  TrackedObject chair=track(1,"chair",Direction.CENTER,now),person=track(2,"person",Direction.CENTER,now);
  List<SceneState.ObjectState> objects=Arrays.asList(
   new SceneState.ObjectState(person,SceneState.Motion.UNKNOWN,SceneState.Depth.unknown(now),SceneState.Risk.MEDIUM,true),
   new SceneState.ObjectState(chair,SceneState.Motion.UNKNOWN,new SceneState.Depth(SceneState.Proximity.NEAR,.95,now),SceneState.Risk.HIGH,true));
  SceneState s=new SceneState(now,true,objects,new EnumMap<>(Direction.class));
  assertEquals("Chair near the center. Stop and rescan.",new NavigationGuidance().evaluate(s,now,true));
 }
 @Test public void invalidConfidenceCannotNameAnObject(){
  for(float confidence:new float[]{.79f,Float.NaN,Float.POSITIVE_INFINITY,1.1f}){
   TrackedObject t=new TrackedObject(1,new Detection("chair",confidence,new Box(.4f,.2f,.6f,.9f)),Direction.CENTER,4,1000);
   assertEquals(NavigationGuidance.UNCLEAR,new NavigationGuidance().evaluate(scene(1000,t),1000,true));
  }
 }
 @Test public void assessmentDoesNotHideNewObstacles(){
  NavigationGuidance n=new NavigationGuidance();
  n.evaluate(scene(1000,track(1,"chair",Direction.CENTER,1000)),1000,true);
  assertEquals("Person near the center. Stop and rescan.",n.evaluate(scene(2000,track(2,"person",Direction.CENTER,2000)),2000,true));
  assertEquals("Person near the center. Stop and rescan.",n.evaluate(scene(4000,track(2,"person",Direction.CENTER,4000)),4000,true));
 }
 @Test public void geminiNaturalDescriptionAndPausesRemainEligible(){
  String narration="A person stands near a doorway.";
  assertTrue(CameraContextSpeech.eligible(narration,10000,11000,"A chair beside a desk.",7000));
  assertFalse(CameraContextSpeech.eligible(narration,10000,11000,"A chair beside a desk.",9000));
  assertFalse(CameraWarningSpeechPolicy.maySpeakNow(NavigationGuidance.UNCLEAR,true));
  assertTrue(CameraWarningSpeechPolicy.maySpeakNow("Chair near the center. Stop and rescan.",true));
 }
 @Test public void actualTrackerExpiryCreatesNewIdentity(){
  AwarenessEngine a=new AwarenessEngine();ScenePerceptionEngine p=new ScenePerceptionEngine();
  NavigationGuidance n=new NavigationGuidance();CameraSpeechQuietPolicy q=new CameraSpeechQuietPolicy();
  long previous=-1;
  for(long start:new long[]{1000,5000}){
   SceneState s=null;
   for(int i=0;i<3;i++){
    long now=start+i*100;
    AwarenessFrame f=a.update(Collections.singletonList(new Detection("chair",.95f,new Box(.4f,.2f,.6f,.9f))),now);
    s=p.update(f.objects,new FrameQuality(120,40,15,1,true),now,now);
   }
   assertNotEquals(previous,s.objects.get(0).track.id);previous=s.objects.get(0).track.id;
   String warning=n.evaluate(s,start+200,true);assertFalse(warning.isEmpty());
   assertTrue(q.maySpeakWarning(warning,s,start+200));q.warningSpoken(warning,s,start+200);
  }
 }
}
