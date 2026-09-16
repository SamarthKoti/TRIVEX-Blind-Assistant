package org.blindassist.core;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;
public class ReadingTextTest {
    private ReadingText.Line line(String text,float confidence,int x,int y) {
        return new ReadingText.Line(text,confidence,x,y,y+10);
    }
    @Test public void ordersLinesAndKeepsMeaningfulText() {
        assertEquals("First line.\nSecond line 123.\nहिन्दी ಕನ್ನಡ",ReadingText.ordered(Arrays.asList(
            line("Second line 123.",90,0,20),line("हिन्दी ಕನ್ನಡ",90,0,40),line("First line.",90,0,0))));
    }
    @Test public void filtersNoiseButPreservesNumbersAndPunctuation() {
        assertEquals("I\na\n42.5%",ReadingText.ordered(Arrays.asList(
            line("garbled",12,0,0),line("@@@",90,0,10),line("x",60,0,20),
            line("I",90,0,30),line("a",90,0,40),line("42.5%",90,0,50))));
    }
    @Test public void removesOnlyOverlappingDuplicates() {
        assertEquals("Repeat\nRepeat",ReadingText.ordered(Arrays.asList(
            line("Repeat",90,0,0),line("Repeat",90,0,2),line("Repeat",90,0,20))));
    }
    @Test public void preservesModerateConfidenceDocumentLine() {
        assertEquals("The first valid line.",ReadingText.ordered(Arrays.asList(line("The first valid line.",55,0,0))));
    }
    @Test public void preservesWordsAroundDamagedSymbol() {
        assertEquals("First last",ReadingText.ordered(Arrays.asList(line("First \uFFFD last",90,0,0))));
    }
    @Test public void tallLineDoesNotSwallowFollowingLine() {
        assertEquals("Heading\nNext line",ReadingText.ordered(Arrays.asList(
            new ReadingText.Line("Heading",90,50,0,30),new ReadingText.Line("Next line",90,0,20,40))));
    }
    @Test public void wordsStartLeftAndEndRight() {
        assertEquals("First middle last.",ReadingText.words(Arrays.asList(new ReadingText.Word("last.",180),new ReadingText.Word("First",0),new ReadingText.Word("middle",70))));
    }
    @Test public void ordersEqualHeightLeftToRight() {
        assertEquals("Left Right",ReadingText.ordered(Arrays.asList(line("Right",90,90,0),line("Left",90,0,0))));
    }
}
