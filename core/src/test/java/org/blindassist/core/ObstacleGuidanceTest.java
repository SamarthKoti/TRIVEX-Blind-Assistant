package org.blindassist.core;

import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class ObstacleGuidanceTest {
 private SceneState chair(float left,float confidence,int frames,long now,boolean stable){
  ScenePerceptionEngine engine=new ScenePerceptionEngine();SceneState scene=null;
  for(int i=0;i<frames;i++){
   long at=now-(frames-1-i)*100;
   Detection detection=new Detection("chair",confidence,new Box(left,.2f,left+.25f,.9f));
   Direction direction=left<.25f?Direction.LEFT:left>.65f?Direction.RIGHT:Direction.CENTER;
   scene=engine.update(Collections.singletonList(new TrackedObject(1,detection,direction,i+1,at)),
       new FrameQuality(120,40,15,stable?1:40,true),at,at);
  }
  return scene;
 }
 @Test public void persistentAheadWarnsWithoutClaimingFreeSpace(){
  SceneState scene=chair(.4f,.85f,3,1000,true);
  assertEquals(SceneState.Risk.MEDIUM,scene.objects.get(0).risk);
  assertEquals(SceneState.Space.UNCERTAIN,scene.regions.get(Direction.CENTER).state);
  assertEquals("Chair near the center. Stop and rescan.",new NavigationGuidance().evaluate(scene,1000,true));
 }
 @Test public void sideObstaclesDoNotBecomeAheadOrWalkingDirections(){
  for(float left:new float[]{0,.72f})assertEquals("Chair on the "+(left==0?"left":"right")+" of the camera view.",
      new NavigationGuidance().evaluate(chair(left,.95f,5,1000,true),1000,true));
 }
 @Test public void uncertainSingleFrameUnstableAndStaleRemainUnclear(){
  assertEquals(NavigationGuidance.UNCLEAR,new NavigationGuidance().evaluate(chair(.4f,.79f,5,1000,true),1000,true));
  assertEquals(NavigationGuidance.UNCLEAR,new NavigationGuidance().evaluate(chair(.4f,.95f,1,1000,true),1000,true));
  assertEquals(NavigationGuidance.UNCLEAR,new NavigationGuidance().evaluate(chair(.4f,.95f,5,1000,false),1000,true));
  assertEquals(NavigationGuidance.UNCLEAR,new NavigationGuidance().evaluate(chair(.4f,.95f,5,1000,true),1800,true));
 }
 @Test public void assessmentDoesNotConsumeDeliveryAndInactiveCameraIsSilent(){
  NavigationGuidance guidance=new NavigationGuidance();
  assertEquals("Chair near the center. Stop and rescan.",guidance.evaluate(chair(.4f,.85f,3,1000,true),1000,true));
  assertEquals("Chair near the center. Stop and rescan.",guidance.evaluate(chair(.4f,.85f,3,5000,true),5000,true));
  assertEquals("Chair near the center. Stop and rescan.",guidance.evaluate(chair(.4f,.85f,3,16000,true),16000,true));
  assertEquals("",guidance.evaluate(null,17000,false));
 }
}
