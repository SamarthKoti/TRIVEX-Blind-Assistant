package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingVoiceControlTest {
    @Test public void interruptsWithoutWaitingForNarrationEndpoint() {
        assertEquals("stop reading",ReadingVoiceControl.command("[unk] text from the speaker stop reading"));
        assertEquals("start reading",ReadingVoiceControl.command("[unk] start reading"));
        assertEquals("back to home",ReadingVoiceControl.command("back to home"));
    }
    @Test public void rejectsIncompleteNegatedAndOldCommands() {
        for(String text:new String[]{"stop","stop read","do not stop reading","stop reading mode","reading a book",""})assertEquals("",ReadingVoiceControl.command(text));
    }
}
