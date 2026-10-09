package org.blindassist.core;
/** Deterministic local assistance. A future validated depth/segmentation adapter may supply OPEN evidence. */
public final class NavigationGuidance {
 public static final String UNCLEAR="Path ahead is unclear. Stop and rescan.";
 private String last="";private long lastAt=-1;
 public String evaluate(SceneState scene,long now,boolean cameraActive){
  if(!cameraActive){reset();return "";}
  String message=UNCLEAR;
  if(scene!=null&&scene.fresh(now)&&scene.stable){
   // A persistent central object can justify a warning without proving that
   // any walking region is blocked or traversable. Keep those gates separate.
   for(SceneState.ObjectState object:scene.objects){
    SceneState.Risk risk=SceneRisk.evaluate(object.track,object.depth,object.centerOverlap,scene.stable,now);
    if(object.track.direction==Direction.CENTER&&object.centerOverlap
        &&(risk==SceneState.Risk.MEDIUM||risk==SceneState.Risk.HIGH||risk==SceneState.Risk.CRITICAL)){
     message="Obstacle ahead. Stop and rescan.";break;
    }
   }
   SceneState.Region center=scene.regions.get(Direction.CENTER),left=scene.regions.get(Direction.LEFT),right=scene.regions.get(Direction.RIGHT);
   if(center!=null&&center.state==SceneState.Space.BLOCKED&&center.verified(now)){
    message="Obstacle ahead. Stop and rescan.";
    if(open(left,now)&&!open(right,now)&&left.confidence-(right==null?0:right.confidence)>=.15)message="Obstacle ahead. Stop. More open space is on your left.";
    else if(open(right,now)&&!open(left,now)&&right.confidence-(left==null?0:left.confidence)>=.15)message="Obstacle ahead. Stop. More open space is on your right.";
   }
  }
  if(lastAt>=0&&now>=lastAt&&(now-lastAt<3000||message.equals(last)&&now-lastAt<15000))return "";
  last=message;lastAt=now;return message;
 }
 private boolean open(SceneState.Region r,long now){return r!=null&&r.state==SceneState.Space.OPEN&&r.verified(now);}
 public void reset(){last="";lastAt=-1;}
}
