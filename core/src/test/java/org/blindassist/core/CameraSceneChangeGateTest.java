package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;
public final class CameraSceneChangeGateTest {
    private int[] pixels(int value){int[] samples=new int[64];java.util.Arrays.fill(samples,value);return samples;}
    @Test public void stationaryAndSensorNoiseAreQuiet(){
        assertFalse(CameraSceneChangeGate.meaningfullyChanged(pixels(0x00505050),pixels(0x00505050)));
        assertFalse(CameraSceneChangeGate.meaningfullyChanged(pixels(0x00505050),pixels(0x00606060)));
    }
    @Test public void meaningfulMovementIsDetected(){
        int[] changed=pixels(0x00505050);
        for(int i=0;i<8;i++)changed[i]=0x00d0d0d0;
        assertTrue(CameraSceneChangeGate.meaningfullyChanged(pixels(0x00505050),changed));
    }
    @Test public void onePixelDoesNotTriggerSceneNarration(){
        int[] changed=pixels(0x00505050);changed[0]=0x00ffffff;
        assertFalse(CameraSceneChangeGate.meaningfullyChanged(pixels(0x00505050),changed));
    }
    @Test public void noBaselineMayRequestInitialDescription(){
        assertTrue(CameraSceneChangeGate.meaningfullyChanged(null,pixels(0x00505050)));
        assertFalse(CameraSceneChangeGate.meaningfullyChanged(pixels(0x00505050),null));
    }
}
