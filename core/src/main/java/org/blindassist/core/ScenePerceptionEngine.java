package org.blindassist.core;
import java.util.*;
/** Fuses existing track IDs with bounded motion history. No depth from box size. */
public final class ScenePerceptionEngine {
 private long lastFrame=-1;
 private final GroundSpaceAnalysis ground=new GroundSpaceAnalysis();
 private final Map<Long,TrackedObject> previous=new HashMap<>();
 private final Map<Long,Integer> motionFrames=new HashMap<>();private final Map<Long,SceneState.Motion> motions=new HashMap<>();
 private final EnumMap<Direction,Integer> blockedFrames=new EnumMap<>(Direction.class);
 public SceneState update(List<TrackedObject> tracks,FrameQuality quality,long capturedAt,long now){
  boolean freshFrame=capturedAt>lastFrame;lastFrame=Math.max(lastFrame,capturedAt);
  boolean stable=freshFrame&&capturedAt>=0&&quality!=null&&quality.usable&&quality.stable&&now>=capturedAt&&now-capturedAt<=700;
  double blockedConfidence=1;
  List<SceneState.ObjectState> objects=new ArrayList<>();Set<Long> ids=new HashSet<>();EnumSet<Direction> blocked=EnumSet.noneOf(Direction.class);
  for(TrackedObject t:tracks){if(now<t.lastSeenMs||now-t.lastSeenMs>700)continue;ids.add(t.id);TrackedObject old=previous.get(t.id);SceneState.Motion motion=SceneState.Motion.UNKNOWN;
   if(stable&&old!=null&&t.lastSeenMs>old.lastSeenMs&&t.lastSeenMs-old.lastSeenMs<=700){float dx=t.detection.box.centerX()-old.detection.box.centerX();motion=dx>.015?SceneState.Motion.RIGHTWARD:dx<-.015?SceneState.Motion.LEFTWARD:SceneState.Motion.STATIONARY;}
   int count=motion==motions.get(t.id)?motionFrames.getOrDefault(t.id,0)+1:1;motions.put(t.id,motion);motionFrames.put(t.id,count);if(count<3)motion=SceneState.Motion.UNKNOWN;
   Box b=t.detection.box;boolean overlap=b.left<.65&&b.right>.35&&b.bottom>.55;
   SceneState.Risk risk=SceneRisk.evaluate(t,SceneState.Depth.unknown(capturedAt),overlap,stable,now);
   if(risk==SceneState.Risk.MEDIUM&&t.detection.confidence>=.9f){blocked.add(Direction.CENTER);blockedConfidence=Math.min(blockedConfidence,t.detection.confidence);}
   objects.add(new SceneState.ObjectState(t,motion,SceneState.Depth.unknown(capturedAt),risk,overlap));previous.put(t.id,t);
  }
  previous.keySet().retainAll(ids);motionFrames.keySet().retainAll(ids);motions.keySet().retainAll(ids);
  EnumMap<Direction,SceneState.Region> regions=new EnumMap<>(Direction.class);
  for(Direction d:Direction.values()){int n=stable&&blocked.contains(d)?blockedFrames.getOrDefault(d,0)+1:0;blockedFrames.put(d,n);regions.put(d,new SceneState.Region(n>=3?SceneState.Space.BLOCKED:SceneState.Space.UNCERTAIN,n>=3?blockedConfidence:0,n,capturedAt));}
  return new SceneState(capturedAt,stable,objects,regions,ground.update(tracks,stable,capturedAt,now));
 }
 public void reset(){ground.reset();lastFrame=-1;previous.clear();motionFrames.clear();motions.clear();blockedFrames.clear();}
}
