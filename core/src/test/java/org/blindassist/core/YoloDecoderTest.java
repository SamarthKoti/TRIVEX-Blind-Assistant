package org.blindassist.core;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class YoloDecoderTest {
    private final YoloDecoder decoder = new YoloDecoder(Arrays.asList("person","chair","car"));
    private final LetterboxTransform square = LetterboxTransform.forImage(640,640,640);
    @Test public void endToEndDecodesClassAndCoordinates() {
        Detection d = decoder.decode(new float[]{64,128,320,576,.9f,1},new long[]{1,1,6},square).get(0);
        assertEquals("chair",d.label); assertEquals(.1f,d.box.left,.0001f);
        assertEquals(.9f,d.box.bottom,.0001f);
    }
    @Test public void portraitPaddingIsRemoved() {
        LetterboxTransform t = LetterboxTransform.forImage(480,640,640);
        Box b = t.restore(80,0,560,640);
        assertEquals(0,b.left,0f); assertEquals(1,b.right,0f);
        assertNull(t.restore(0,0,50,100));
    }
    @Test public void landscapePaddingIsRemoved() {
        LetterboxTransform t = LetterboxTransform.forImage(1280,720,640);
        Box b = t.restore(0,140,640,500);
        assertEquals(0,b.top,0f); assertEquals(1,b.bottom,0f);
        assertNull(t.restore(0,0,100,100));
    }
    @Test public void oddResizeRoundTripIsExact() {
        LetterboxTransform t = LetterboxTransform.forImage(641,479,640);
        Box b = t.restore(t.padLeft,t.padTop,t.padLeft+t.resizedWidth,t.padTop+t.resizedHeight);
        assertEquals(1,b.right,0f); assertEquals(1,b.bottom,0f);
    }
    @Test public void boxesAreClampedAndInvalidGeometryRejected() {
        Box b = square.restore(-100,-100,800,800);
        assertEquals(0,b.left,0f); assertEquals(1,b.right,0f);
        assertNull(square.restore(100,0,50,20));
        assertNull(square.restore(Float.NaN,0,100,100));
    }
    @Test public void rawAnchorMajorScoresDecode() {
        List<Detection> d = decoder.decode(new float[]{320,320,200,200,.1f,.9f,.2f},new long[]{1,1,7},square);
        assertEquals(1,d.size()); assertEquals("chair",d.get(0).label);
    }
    @Test public void rawChannelsMajorScoresDecode() {
        List<Detection> d = decoder.decode(new float[]{320,320,200,200,.1f,.9f,.2f},new long[]{1,7,1},square);
        assertEquals("chair",d.get(0).label);
    }
    @Test public void nmsSuppressesSameClassButPreservesDifferentClasses() {
        float[] data={320,320,200,200,.9f,.1f,.1f, 320,320,200,200,.8f,.1f,.1f,
            320,320,200,200,.1f,.95f,.1f};
        List<Detection> d=decoder.decode(data,new long[]{1,3,7},square);
        assertEquals(2,d.size()); assertEquals("chair",d.get(0).label); assertEquals("person",d.get(1).label);
    }
    @Test public void endToEndDoesNotApplyAnotherNms() {
        float[] data={100,100,300,300,.9f,1, 100,100,300,300,.8f,1};
        assertEquals(2,decoder.decode(data,new long[]{1,2,6},square).size());
    }
    @Test public void invalidClassIndicesAreRejected() {
        for (float c : new float[]{-1,3,1.5f,Float.NaN,Float.POSITIVE_INFINITY})
            assertTrue(decoder.decode(new float[]{0,0,200,200,.9f,c},new long[]{1,1,6},square).isEmpty());
    }
    @Test public void nonfiniteOrLowScoresAreRejected() {
        for (float c : new float[]{-.1f,.1f,1.1f,Float.NaN,Float.POSITIVE_INFINITY})
            assertTrue(decoder.decode(new float[]{0,0,200,200,c,1},new long[]{1,1,6},square).isEmpty());
    }
    @Test public void malformedShapesFailLoudly() {
        assertThrows(IllegalArgumentException.class,()->decoder.decode(new float[6],new long[]{2,1,3},square));
        assertThrows(IllegalArgumentException.class,()->decoder.decode(new float[6],new long[]{1,2,6},square));
        assertThrows(IllegalArgumentException.class,()->decoder.decode(new float[8],new long[]{1,1,8},square));
        assertThrows(IllegalArgumentException.class,()->decoder.decode(new float[0],new long[]{1,0,6},square));
    }
    @Test public void detectionsAreCappedAndSorted() {
        float[] rows = new float[40*6];
        for(int i=0;i<40;i++) {
            rows[i*6]=10; rows[i*6+1]=10; rows[i*6+2]=100; rows[i*6+3]=100;
            rows[i*6+4]=.5f+i*.01f; rows[i*6+5]=1;
        }
        List<Detection> d=decoder.decode(rows,new long[]{1,40,6},square);
        assertEquals(30,d.size()); assertEquals(.89f,d.get(0).confidence,.0001f);
    }
}

