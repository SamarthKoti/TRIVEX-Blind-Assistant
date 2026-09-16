package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingPositionTest {
    @Test public void pauseResumeUsesSameSource() {
        ReadingPosition p=new ReadingPosition();p.select("First word\nLast word.");p.advance(6);
        p.select("Changed camera frame");assertEquals(6,p.position());assertEquals("First word\nLast word.",p.text());
    }
    @Test public void repeatedCyclesAndStaleOffsetsNeverRewind() {
        ReadingPosition p=new ReadingPosition();p.select("One two three four.");
        for(int n:new int[]{4,8,14}){p.advance(n);p.select("One two three four.");p.advance(n-1);assertEquals(n,p.position());}
    }
    @Test public void endDoesNotRestartSameDocument() {
        ReadingPosition p=new ReadingPosition();p.select("First.\nLast.");p.advance(500);
        assertTrue(p.complete());p.select("First.\nLast.");assertTrue(p.complete());
    }
    @Test public void newPageSkipsReadOverlap() {
        ReadingPosition p=new ReadingPosition();p.select("First line\nLast line");p.advance(1000);
        p.select("Last line\nNew line");assertEquals("New line",p.text().substring(p.position()));
    }
    @Test public void exitAndNewSnapshotClearPosition() {
        ReadingPosition p=new ReadingPosition();p.select("Some text");p.advance(5);p.clear();p.select("New snapshot");assertEquals(0,p.position());
    }
}
