package org.blindassist.core;

import java.util.Locale;

/** Camera-relative cautions only; image evidence never establishes a walking route. */
public final class NavigationGuidance {
 public static final String UNCLEAR="Path ahead is unclear. Stop and rescan.";
 /** Assessment only. Delivery state belongs to CameraSpeechQuietPolicy after TTS acceptance. */
 public String evaluate(SceneState scene,long now,boolean cameraActive){
  if(!cameraActive)return "";
  SceneState.ObjectState object=selected(scene,now);
  if(object!=null)return warning(object);
  return blocked(scene,now)?"Obstacle ahead. Stop and rescan.":UNCLEAR;
 }
 static boolean blocked(SceneState scene,long now){
  if(scene==null||!scene.stable||!scene.fresh(now))return false;
  SceneState.Region center=scene.regions.get(Direction.CENTER);
  return center!=null&&center.state==SceneState.Space.BLOCKED&&center.verified(now);
 }
 static SceneState.ObjectState selected(SceneState scene,long now){
  if(scene==null||!scene.stable||!scene.fresh(now))return null;
  SceneState.ObjectState best=null;
  for(SceneState.ObjectState o:scene.objects){
   if(o==null||o.track==null||o.track.detection==null||o.track.direction==null)continue;
   float confidence=o.track.detection.confidence;
   if(!Float.isFinite(confidence)||confidence>1||o.track.detection.label==null||o.track.detection.label.trim().isEmpty())continue;
   SceneState.Risk risk=risk(o,scene,now);
   if(risk==SceneState.Risk.IGNORE)continue;
   // Center warnings retain the existing overlap and MEDIUM risk requirements.
   if(o.track.direction==Direction.CENTER&&(!o.centerOverlap||risk.ordinal()<SceneState.Risk.MEDIUM.ordinal()))continue;
   if(best==null||rank(o,scene,now)>rank(best,scene,now)
       ||rank(o,scene,now)==rank(best,scene,now)&&(o.track.id>best.track.id || o.track.id==best.track.id&&o.track.detection.label.compareTo(best.track.detection.label)<0))best=o;
  }
  // Verified center evidence takes priority over a side-only observation.
  return best!=null&&best.track.direction!=Direction.CENTER&&blocked(scene,now)?null:best;
 }
 private static SceneState.Risk risk(SceneState.ObjectState o,SceneState s,long now){
  return SceneRisk.evaluate(o.track,o.depth,o.centerOverlap,s.stable,now);
 }
 private static int rank(SceneState.ObjectState o,SceneState s,long now){
  return (o.track.direction==Direction.CENTER?10:0)+risk(o,s,now).ordinal();
 }
 static String warning(SceneState.ObjectState o){
  String label=o.track.detection.label.trim().toLowerCase(Locale.ROOT);
  label=label.substring(0,1).toUpperCase(Locale.ROOT)+label.substring(1);
  String region=o.track.direction==Direction.CENTER?"near the center":"on the "+(o.track.direction==Direction.LEFT?"left":"right")+" of the camera view";
  return label+" "+region+(o.track.direction==Direction.CENTER?". Stop and rescan.":".");
 }
 /** Shared camera wording and deduplication key across stable and moving observations. */
 public static String observation(TrackedObject track){
  String label=track.detection.label.trim().toLowerCase(Locale.ROOT);
  label=label.substring(0,1).toUpperCase(Locale.ROOT)+label.substring(1);
  return label+(track.direction==Direction.CENTER?" near the center of the camera view.":
      " on the "+(track.direction==Direction.LEFT?"left":"right")+" of the camera view.");
 }
 private static String key(SceneState.ObjectState o,SceneState s,long now){
  return o.track.id+":"+o.track.detection.label.toLowerCase(Locale.ROOT)+":"+o.track.direction+":"+risk(o,s,now);
 }
 static String obstacleKey(String warning,SceneState scene,long now){
  SceneState.ObjectState o=selected(scene,now);
  if(o!=null&&(warning(o).equals(warning)||"Obstacle ahead. Stop and rescan.".equals(warning)))return key(o,scene,now);
  return blocked(scene,now)?"verified-blocked-center":"";
 }
 public void reset(){ /* No delivery state in assessment. */ }
}
