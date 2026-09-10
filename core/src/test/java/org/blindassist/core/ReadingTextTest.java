package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingTextTest {
    @Test public void emptyDoesNotInventText() { assertTrue(ReadingText.forSpeech(null).startsWith("No readable text")); }
    @Test public void whitespaceNormalizesForSpeech() { assertEquals("Captured text. Room 204", ReadingText.forSpeech(" Room\n\t204 ")); }
    @Test public void preservesRecognizedNumbersAndWords() { assertEquals("Captured text. Exit B-12", ReadingText.forSpeech("Exit B-12")); }
    @Test public void limitsLongReadingAndExplainsTruncation() {
        String output = ReadingText.forSpeech("word ".repeat(500));
        assertTrue(output.length() < 1350); assertTrue(output.contains("Reading shortened"));
    }
    @Test public void doesNotCutSurrogatePair() {
        String output = ReadingText.forSpeech("a".repeat(1199) + "\uD83D\uDE00" + "b".repeat(100));
        assertFalse(output.contains("\uD83D"));
    }
}
