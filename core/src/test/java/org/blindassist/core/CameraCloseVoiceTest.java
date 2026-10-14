package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class CameraCloseVoiceTest {
    @Test public void rejectedPauseEchoCannotBecomeALateFinalCommand() {
        VoiceUtterance gate=new VoiceUtterance();
        gate.observePauseEcho(VoiceCommandPolicy.echo("close","The door is close.",true));
        gate.observePauseEcho(false); // Playback and the hold ended before recognition finished.
        assertTrue(gate.pauseEcho());
        assertFalse(gate.finish());
        assertFalse(gate.pauseEcho()); // A new user utterance is eligible again.
        gate.observePauseEcho(true);gate.clear();assertFalse(gate.pauseEcho());
    }
    @Test public void closeCanInterruptAnEarlierPartialWithoutOpeningSensitiveActions() {
        VoiceUtterance gate=new VoiceUtterance();
        gate.acceptPartial();
        for(String phrase:new String[]{"close camera","pause camera","stop detection","stop speaking","i got it"}) {
            assertTrue(phrase,gate.delivered() && VoiceCommandPolicy.canInterruptPending(phrase,"open camera",true));
        }
        assertFalse(VoiceCommandPolicy.canInterruptPending("close","open camera",true));
        assertFalse(VoiceCommandPolicy.canInterruptPending("stop","open camera",true));
        assertTrue(gate.finish());
        assertTrue(VoiceCommandPolicy.canInterruptPending("close","open camera",false));
        assertFalse(gate.finish());
        for(String phrase:new String[]{"close camera","pause camera","stop detection","close"})
            assertFalse(phrase,VoiceCommandPolicy.canInterruptPending(phrase,"close camera",false));
        for(String phrase:new String[]{"do not close camera","close camera please","a door is close","close reading mode","emergency call","cancel sos","open camera","stop detection later"})
            assertFalse(phrase,VoiceCommandPolicy.canInterruptPending(phrase,"open camera",true));
    }
    @Test public void cameraCloseStillHonorsEchoAndConfidence() {
        for(String phrase:new String[]{"close","close camera","pause camera","stop detection"}) {
            assertTrue(VoiceCommandPolicy.echo(phrase,"Say "+phrase+" to finish.",true));
            assertFalse(VoiceCommandPolicy.echo(phrase,"A chair is ahead.",true));
            assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.PAUSE,.24,.9));
            assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.PAUSE,.5,.54));
        }
    }
    @Test public void nativeTranslatedAliasesRemainExact() {
        for(String language:new String[]{"hi","kn","mr","te"}) {
            for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet())
                assertEquals(entry.getValue(),CommandRegistry.nativeCanonical(entry.getKey(),language));
            assertEquals("",CommandRegistry.nativeCanonical("do not close camera",language));
        }
    }
    @Test public void speechCancellationRemainsSeparateFromSosCancellation() {
        for(String phrase:new String[]{"stop","stop speaking","got it","enough"})
            assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse(phrase).kind);
        for(String phrase:new String[]{"cancel","cancel sos","cancel s o s"})
            assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse(phrase).kind);
    }
    @Test public void cameraClosingCommandsRemainSupported() {
        for (String phrase : new String[]{
            "close", "close camera", "pause camera", "stop detection"
        }) {
            AssistantCommand.Kind kind = AssistantCommand.parse(phrase).kind;
            assertEquals(phrase, AssistantCommand.Kind.PAUSE, kind);
            assertTrue(phrase, VoiceCommandPolicy.fast(kind));
        }

        assertEquals(
            AssistantCommand.Kind.STOP_SPEAKING,
            AssistantCommand.parse("stop speaking").kind
        );
    }
}
