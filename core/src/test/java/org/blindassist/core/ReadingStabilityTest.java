package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingStabilityTest {
    @Test public void slightMovementDoesNotMixFrames() {
        ReadingStability s=new ReadingStability();
        assertEquals("First line\nLast line",s.accept("First line\nLast line"));
        assertEquals("First line\nLast line",s.accept("First line\nLast line"));
        assertEquals("First line\nLast line",s.accept("Last line"));
        assertEquals("First line\nLast line",s.accept("New page"));
        assertEquals("New page",s.accept("New page"));
    }
    @Test public void duplicateFramesKeepExactlyOneDocument() {
        ReadingStability s=new ReadingStability();s.accept("One\nTwo");
        for(int i=0;i<20;i++)assertEquals("One\nTwo",s.accept("One\nTwo"));
    }
    @Test public void whitespaceJitterAndReset() {
        ReadingStability s=new ReadingStability();s.accept("One  two");
        assertEquals("One two",s.accept("One two"));s.clear();
        assertEquals("One two",s.accept("One two"));
    }
}
