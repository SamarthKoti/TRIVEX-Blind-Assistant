package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class LocationFixTest {
    @Test public void freshPreciseAndApproximateFixesWork() {
        assertTrue(LocationFix.valid(0,15,75,true,5));
        assertTrue(LocationFix.valid(10_000_000_000L,15,75,true,1500));
    }
    @Test public void staleAndMalformedFixesCannotBecomeHome() {
        assertFalse(LocationFix.valid(10_000_000_001L,15,75,true,5));
        assertFalse(LocationFix.valid(-1,15,75,true,5));
        assertFalse(LocationFix.valid(0,Double.NaN,75,true,5));
        assertFalse(LocationFix.valid(0,91,75,true,5));
        assertFalse(LocationFix.valid(0,15,181,true,5));
        assertFalse(LocationFix.valid(0,15,75,false,0));
        assertFalse(LocationFix.valid(0,15,75,true,Float.NaN));
    }
}
