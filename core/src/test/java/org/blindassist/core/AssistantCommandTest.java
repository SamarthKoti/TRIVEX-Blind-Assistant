package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class AssistantCommandTest {
    @Test public void newControlPhrases() { assertEquals(AssistantCommand.Kind.READING,AssistantCommand.parse("reading mode").kind);assertEquals(AssistantCommand.Kind.CALL,AssistantCommand.parse("emergency call").kind);assertEquals(AssistantCommand.Kind.LOCATION,AssistantCommand.parse("emergency location").kind);assertEquals(AssistantCommand.Kind.MUTE,AssistantCommand.parse("auto off").kind);assertEquals(AssistantCommand.Kind.UNMUTE,AssistantCommand.parse("auto on").kind);assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not emergency call").kind); }
    @Test public void standaloneEmergency() { assertEquals(AssistantCommand.Kind.EMERGENCY,AssistantCommand.parse(" EMERGENCY ").kind);assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not emergency").kind);assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("emergency please").kind); }
    @Test public void readingStopAndObjectSwitch() {
        assertEquals(AssistantCommand.Kind.STOP_READING,AssistantCommand.parse("stop reading").kind);
        assertEquals(AssistantCommand.Kind.CAMERA,AssistantCommand.parse("open object detection mode").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not stop reading").kind);
    }
    @Test public void snapshotReadingCommands() {
        assertEquals(AssistantCommand.Kind.START_READING,AssistantCommand.parse("start reading").kind);
        assertEquals(AssistantCommand.Kind.SNAPSHOT,AssistantCommand.parse("take snapshot").kind);
        assertEquals(AssistantCommand.Kind.SNAPSHOT,AssistantCommand.parse("click photo").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not take snapshot").kind);
    }
    @Test public void stopReaderDiffersFromStopSpeech() {
        assertEquals(AssistantCommand.Kind.STOP_READING_MODE,AssistantCommand.parse("stop reading mode").kind);
        assertEquals(AssistantCommand.Kind.STOP_READING,AssistantCommand.parse("stop reading").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not stop reading mode").kind);
    }
    @Test public void backHomeCommand() {
        assertEquals(AssistantCommand.Kind.BACK_HOME,AssistantCommand.parse("back to home").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not back to home").kind);
    }
    @Test public void modes() { assertEquals(AssistantCommand.Kind.READING,AssistantCommand.parse("open reading mode").kind); }
    @Test public void offlineKannadaAlias() { assertEquals("kn",AssistantCommand.parse("change the language to three").value);assertEquals("kn",AssistantCommand.parse("change language to canada").value); }
    @Test public void languages() { assertEquals("kn",AssistantCommand.parse("change the language to Kannada").value); assertEquals("te",AssistantCommand.parse("change language to telgu").value); }
    @Test public void speeds() { assertEquals("1.5",AssistantCommand.parse("fix to 1.5x").value); assertEquals("2.0",AssistantCommand.parse("fix to2x").value); assertEquals("1.5",AssistantCommand.parse("fix to one point five").value); }
    @Test public void rejectsUnsupportedSpeed() { assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("fix to NaN").kind); assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("fix to 9x").kind); }
    @Test public void rejectsNegation() { assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not sos call").kind); assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("please say sos call").kind); }
    @Test public void emergencyPhrases() { assertEquals(AssistantCommand.Kind.LOCATION,AssistantCommand.parse("s o s location").kind); assertEquals(AssistantCommand.Kind.CALL,AssistantCommand.parse("sos call").kind); }
    @Test public void contactValidation() { assertEquals("+919876543210",AssistantCommand.normalizePhone("+91 98765-43210")); assertEquals("",AssistantCommand.normalizePhone("*123#")); assertEquals("",AssistantCommand.normalizePhone("112")); }
    @Test public void spokenDigits() { assertEquals("9876543210",AssistantCommand.parse("set emergency number nine eight seven six five four three two one zero").value); }
}
