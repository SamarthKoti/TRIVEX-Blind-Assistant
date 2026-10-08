package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.blindassist.core.ReadingContent.Boundary.*;
public class ReadingContentTest {
 @Test public void boundedSignNeedsNoPageBorder(){assertEquals(COMPLETE_ENOUGH,ReadingContent.boundary(200,200,800,250,1000,800,1));}
 @Test public void detectsEachVisibleEdge(){
  assertEquals(PARTIAL_TOP,ReadingContent.boundary(50,0,950,600,1000,800,10));
  assertEquals(PARTIAL_BOTTOM,ReadingContent.boundary(50,50,950,798,1000,800,10));
  assertEquals(PARTIAL_LEFT,ReadingContent.boundary(0,50,950,600,1000,800,10));
  assertEquals(PARTIAL_RIGHT,ReadingContent.boundary(50,50,998,600,1000,800,10));
 }
 @Test public void emptyBoundsNeverProveCompleteness(){assertEquals(UNCERTAIN,ReadingContent.boundary(0,0,0,0,1000,800,0));}
}
