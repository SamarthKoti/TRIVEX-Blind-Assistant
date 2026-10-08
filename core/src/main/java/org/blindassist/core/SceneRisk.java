package org.blindassist.core;
/** Depth must come from a validated provider; image area is never a distance. */
public final class SceneRisk {
 private SceneRisk(){}
 public static SceneState.Risk evaluate(TrackedObject track,SceneState.Depth depth,boolean center,boolean stable,long now){
  if(!stable||track.seenCount<3||track.detection.confidence<.8||now<track.lastSeenMs||now-track.lastSeenMs>700)return SceneState.Risk.IGNORE;
  if(!center)return SceneState.Risk.LOW;
  if(depth!=null&&Double.isFinite(depth.confidence)&&depth.confidence>=.9&&depth.confidence<=1&&now>=depth.timestamp&&now-depth.timestamp<=700){
   if(depth.proximity==SceneState.Proximity.VERY_NEAR)return SceneState.Risk.CRITICAL;
   if(depth.proximity==SceneState.Proximity.NEAR)return SceneState.Risk.HIGH;
  }
  return SceneState.Risk.MEDIUM;
 }
}
