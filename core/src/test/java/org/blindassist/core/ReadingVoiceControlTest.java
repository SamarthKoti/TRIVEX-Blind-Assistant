package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReadingVoiceControlTest {
    @Test public void stopBypassesPendingStartButNotDuplicateStop() {
        assertTrue(ReadingVoiceControl.canInterruptPending("stop reading","start reading"));
        assertTrue(ReadingVoiceControl.canInterruptPending("cancel","start reading"));
        assertFalse(ReadingVoiceControl.canInterruptPending("stop reading","stop reading"));
        assertTrue(ReadingVoiceControl.canInterruptPending("take snapshot","start reading"));
        assertTrue(ReadingVoiceControl.canInterruptPending("back to home","start reading"));
        assertTrue(ReadingVoiceControl.canInterruptPending("start reading","stop reading"));
        assertFalse(ReadingVoiceControl.canInterruptPending("open camera","start reading"));
    }
    @Test public void promptsCannotCaptureOrExit() {
        assertTrue(ReadingVoiceControl.echo("take snapshot","Some lines are unclear. Take a snapshot.",true));
        assertTrue(ReadingVoiceControl.echo("click photo","Snapshot captured.",true));
        assertTrue(ReadingVoiceControl.echo("take snapshot","फोटो लें।",true));
        assertTrue(ReadingVoiceControl.echo("take snapshot","ಫೋಟೋ ತೆಗೆದುಕೊಳ್ಳಿ.",true));
        assertTrue(ReadingVoiceControl.echo("take snapshot","फोटो घ्या.",true));
        assertTrue(ReadingVoiceControl.echo("take snapshot","ఫోటో తీయండి.",true));
        assertTrue(ReadingVoiceControl.echo("back to home","Return back to home",true));
        assertFalse(ReadingVoiceControl.echo("take snapshot","Take a snapshot.",false));
        assertFalse(ReadingVoiceControl.echo("stop reading","Say stop reading",true));
        assertFalse(ReadingVoiceControl.echo("cancel","cancel",true));
    }
    @Test public void interruptsWithoutWaitingForNarrationEndpoint() {
        assertEquals("stop reading",ReadingVoiceControl.command("[unk] text from the speaker stop reading"));
        assertEquals("start reading",ReadingVoiceControl.command("[unk] start reading"));
        assertEquals("back to home",ReadingVoiceControl.command("back to home"));
    }
    @Test public void rejectsIncompleteNegatedAndOldCommands() {
        for(String text:new String[]{"stop","stop read","do not stop reading","stop reading mode","reading a book",""})assertEquals("",ReadingVoiceControl.command(text));
    }
}
