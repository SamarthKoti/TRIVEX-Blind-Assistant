package org.blindassist.core;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GroundSpaceAnalysisTest {
    private TrackedObject track(long id,float left,float right,float confidence,long now) {
        return new TrackedObject(id,new Detection("chair",confidence,new Box(left,.2f,right,.95f)),Direction.CENTER,3,now);
    }
    private Map<Direction,GroundSpaceAnalysis.Region> confirmed(GroundSpaceAnalysis a,float left,float right) {
        Map<Direction,GroundSpaceAnalysis.Region> r=null;
        for(int i=1;i<=3;i++)r=a.update(Collections.singletonList(track(1,left,right,.95f,i*100)),true,i*100,i*100);
        return r;
    }
    @Test public void emptyImagesNeverEstablishGroundOrClearance() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();
        for(int i=0;i<10;i++)for(GroundSpaceAnalysis.Region r:a.update(Collections.emptyList(),true,i*100,i*100).values()) {
            assertEquals(GroundSpaceAnalysis.State.UNKNOWN,r.state);
            assertEquals(GroundSpaceAnalysis.Evidence.NO_GROUND_OR_CLEARANCE,r.evidence);
            assertEquals(0,r.confidence,0);
        }
    }
    @Test public void eachImageThirdHasIndependentEvidence() {
        Direction[] directions={Direction.LEFT,Direction.CENTER,Direction.RIGHT};
        for(int i=0;i<3;i++) {
            Map<Direction,GroundSpaceAnalysis.Region> regions=confirmed(new GroundSpaceAnalysis(),i/3f+.03f,i/3f+.27f);
            for(Direction d:directions)assertEquals(d==directions[i]?GroundSpaceAnalysis.State.BLOCKED:GroundSpaceAnalysis.State.UNKNOWN,regions.get(d).state);
            assertEquals(GroundSpaceAnalysis.Evidence.TRACKED_OBJECT_OVERLAP,regions.get(directions[i]).evidence);
        }
    }
    @Test public void spanningObjectCanOccupyMultipleImageRegions() {
        for(GroundSpaceAnalysis.Region r:confirmed(new GroundSpaceAnalysis(),0,1).values())assertEquals(GroundSpaceAnalysis.State.BLOCKED,r.state);
    }
    @Test public void requiresThreeFreshAgreementsForSameTrack() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();
        for(int i=1;i<=3;i++) {
            GroundSpaceAnalysis.Region r=a.update(Collections.singletonList(track(1,.4f,.6f,.95f,i*100)),true,i*100,i*100).get(Direction.CENTER);
            assertEquals(i==3?GroundSpaceAnalysis.State.BLOCKED:GroundSpaceAnalysis.State.UNKNOWN,r.state);
            assertEquals(i,r.agreement);
        }
    }
    @Test public void changingTrackIdsDoNotAccumulateAgreement() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();
        for(int i=1;i<=10;i++)assertEquals(GroundSpaceAnalysis.State.UNKNOWN,a.update(Collections.singletonList(track(i,.4f,.6f,.95f,i*100)),true,i*100,i*100).get(Direction.CENTER).state);
    }
    @Test public void invalidLowConfidenceAndInsufficientTrackPersistenceStayUnknown() {
        for(float c:new float[]{.89f,Float.NaN,Float.POSITIVE_INFINITY,1.1f}) {
            GroundSpaceAnalysis a=new GroundSpaceAnalysis();
            for(int i=1;i<=4;i++)assertEquals(GroundSpaceAnalysis.State.UNKNOWN,a.update(Collections.singletonList(track(1,.4f,.6f,c,i*100)),true,i*100,i*100).get(Direction.CENTER).state);
        }
        TrackedObject t=new TrackedObject(1,new Detection("chair",.99f,new Box(.4f,.2f,.6f,.9f)),Direction.CENTER,1,100);
        assertEquals(0,new GroundSpaceAnalysis().update(Collections.singletonList(t),true,100,100).get(Direction.CENTER).agreement);
    }
    @Test public void unstableStaleRepeatedAndFutureFramesInvalidateEvidence() {
        for(int mode=0;mode<4;mode++) {
            GroundSpaceAnalysis a=new GroundSpaceAnalysis();confirmed(a,.4f,.6f);
            long captured=mode==1?400:mode==2?300:mode==3?500:400;
            long now=mode==1?1200:400;
            GroundSpaceAnalysis.Region r=a.update(Collections.singletonList(track(1,.4f,.6f,.95f,now)),mode!=0,captured,now).get(Direction.CENTER);
            assertEquals(GroundSpaceAnalysis.State.UNKNOWN,r.state);
            assertEquals(0,r.agreement);
        }
    }
    @Test public void longGapAndResetRequireNewAgreement() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();confirmed(a,.4f,.6f);
        assertEquals(1,a.update(Collections.singletonList(track(1,.4f,.6f,.95f,2000)),true,2000,2000).get(Direction.CENTER).agreement);
        a.reset();assertEquals(1,a.update(Collections.singletonList(track(1,.4f,.6f,.95f,100)),true,100,100).get(Direction.CENTER).agreement);
    }
    @Test public void oldTrackCannotBeReplayedIntoFreshFrames() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();TrackedObject t=track(1,.4f,.6f,.95f,100);
        for(int i=1;i<=4;i++)assertEquals(GroundSpaceAnalysis.State.UNKNOWN,a.update(Collections.singletonList(t),true,i*100,i*100).get(Direction.CENTER).state);
    }
    @Test public void upperImageAndTinyOverlapsDoNotProveLowerImageOccupancy() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();
        TrackedObject t=new TrackedObject(1,new Detection("chair",.95f,new Box(.4f,0,.6f,.5f)),Direction.CENTER,5,100);
        assertEquals(0,a.update(Collections.singletonList(t),true,100,100).get(Direction.CENTER).agreement);
        assertEquals(GroundSpaceAnalysis.State.UNKNOWN,confirmed(new GroundSpaceAnalysis(),.32f,.34f).get(Direction.CENTER).state);
    }
    @Test public void disappearedObjectBecomesUnknownAndStoredResultExpires() {
        GroundSpaceAnalysis a=new GroundSpaceAnalysis();GroundSpaceAnalysis.Region r=confirmed(a,.4f,.6f).get(Direction.CENTER);
        assertEquals(GroundSpaceAnalysis.State.BLOCKED,r.stateAt(1000));
        assertEquals(GroundSpaceAnalysis.State.UNKNOWN,r.stateAt(1001));
        assertEquals(GroundSpaceAnalysis.State.UNKNOWN,a.update(Collections.emptyList(),true,400,400).get(Direction.CENTER).state);
    }
    @Test public void integratesWithSceneWithoutChangingPhaseOneOrCreatingDepth() {
        ScenePerceptionEngine p=new ScenePerceptionEngine();SceneState s=null;
        for(int i=1;i<=3;i++)s=p.update(Collections.singletonList(track(1,.4f,.6f,.95f,i*100)),new FrameQuality(120,40,15,1,true),i*100,i*100);
        assertEquals(GroundSpaceAnalysis.State.BLOCKED,s.groundRegions.get(Direction.CENTER).state);
        assertEquals(SceneState.Proximity.UNKNOWN,s.objects.get(0).depth.proximity);
        assertEquals("Chair near the center. Stop and rescan.",new NavigationGuidance().evaluate(s,300,true));
        p.reset();s=p.update(Collections.emptyList(),new FrameQuality(120,40,15,1,true),400,400);
        for(GroundSpaceAnalysis.Region r:s.groundRegions.values())assertEquals(GroundSpaceAnalysis.State.UNKNOWN,r.state);
    }
}
