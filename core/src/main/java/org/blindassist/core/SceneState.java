package org.blindassist.core;
import java.util.*;
/** Immutable image-space evidence; UNKNOWN is not free space. */
public final class SceneState {
 public enum Space { OPEN, BLOCKED, UNCERTAIN }
 public enum Proximity { VERY_NEAR, NEAR, MEDIUM, FARTHER, UNKNOWN }
 public enum Motion { APPROACHING, LEAVING, LEFTWARD, RIGHTWARD, STATIONARY, UNKNOWN }
 public enum Risk { IGNORE, LOW, MEDIUM, HIGH, CRITICAL }
 public static final class Depth {
  public final Proximity proximity;public final double confidence;public final long timestamp;
  public Depth(Proximity proximity,double confidence,long timestamp){this.proximity=proximity;this.confidence=confidence;this.timestamp=timestamp;}
  public static Depth unknown(long time){return new Depth(Proximity.UNKNOWN,0,time);}
 }
 public static final class Region {
  public final Space state;public final double confidence;public final int agreement;public final long timestamp;
  public Region(Space state,double confidence,int agreement,long timestamp){this.state=state;this.confidence=confidence;this.agreement=agreement;this.timestamp=timestamp;}
  public boolean verified(long now){return timestamp>=0&&confidence>=.9&&confidence<=1&&agreement>=3&&now>=timestamp&&now-timestamp<=700;}
 }
 public static final class ObjectState {
  public final TrackedObject track;public final Motion motion;public final Depth depth;public final Risk risk;public final boolean centerOverlap;
  public ObjectState(TrackedObject track,Motion motion,Depth depth,Risk risk,boolean centerOverlap){this.track=track;this.motion=motion;this.depth=depth;this.risk=risk;this.centerOverlap=centerOverlap;}
 }
 /** Separate evidence assessment; legacy regions remain Phase 1 warning inputs. */
 public final Map<Direction,GroundSpaceAnalysis.Region> groundRegions;
 public final long timestamp;public final boolean stable;public final List<ObjectState> objects;public final Map<Direction,Region> regions;
 public SceneState(long timestamp,boolean stable,List<ObjectState> objects,Map<Direction,Region> regions){
  this(timestamp,stable,objects,regions,GroundSpaceAnalysis.unknown(timestamp));
 }
 public SceneState(long timestamp,boolean stable,List<ObjectState> objects,Map<Direction,Region> regions,Map<Direction,GroundSpaceAnalysis.Region> groundRegions){this.timestamp=timestamp;this.stable=stable;this.objects=Collections.unmodifiableList(new ArrayList<>(objects));this.regions=Collections.unmodifiableMap(new EnumMap<>(regions));this.groundRegions=Collections.unmodifiableMap(new EnumMap<>(groundRegions));}
 public boolean fresh(long now){return timestamp>=0&&now>=timestamp&&now-timestamp<=700;}
}
