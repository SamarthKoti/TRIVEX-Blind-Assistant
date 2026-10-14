package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

/** Offline voice reliability guardrails; no microphone or network used by this suite. */
public class VoiceReliabilityFix5Test {
    @Test public void cameraCommandsHaveUnambiguousFullPhrases() {
        for(String phrase:new String[]{"close","close camera","stop camera","camera off","pause camera","stop detection"}) {
            assertEquals(phrase,AssistantCommand.Kind.PAUSE,AssistantCommand.parse(phrase).kind);
            assertTrue(phrase,VoiceCommandPolicy.available(AssistantCommand.parse(phrase).kind,false));
        }
        for(String phrase:new String[]{"do not close camera","camera office","stop camera later","stop reading","start camera"}) {
            assertNotEquals(phrase,AssistantCommand.Kind.PAUSE,AssistantCommand.parse(phrase).kind);
        }
    }

    @Test public void sosCannotActivateFromAnUnconfirmedPartial() {
        AssistantCommand.Kind kind=AssistantCommand.parse("open s o s").kind;
        assertEquals(AssistantCommand.Kind.SOS,kind);
        assertFalse(VoiceCommandPolicy.fast(kind)); // Offline partials cannot open the SOS panel.
        assertFalse(VoiceCommandPolicy.confidence(kind,.74,.99));
        assertTrue(VoiceCommandPolicy.confidence(kind,.90,.95));
        assertFalse(VoiceCommandPolicy.canInterruptPending("open s o s","open camera",true));
        assertNotEquals(AssistantCommand.Kind.SOS,AssistantCommand.parse("cancel sos").kind);
    }

    @Test public void backgroundUnknownSpeechMustNeverAutomaticallyTakeTheMicrophone() {
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.NONE,false,false,false,1,1));
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.CAMERA,false,false,false,1,1));
        assertEquals(AssistantCommand.Kind.ASK_ASSISTANT,AssistantCommand.parse("ask assistant").kind);
        assertTrue(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.ASK_ASSISTANT,false,false,false,.9,.95));
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.ASK_ASSISTANT,true,false,false,.9,.95));
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.ASK_ASSISTANT,false,true,false,.9,.95));
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.ASK_ASSISTANT,false,false,true,.9,.95));
        assertFalse(VoiceCommandPolicy.semanticRequested(AssistantCommand.Kind.ASK_ASSISTANT,false,false,false,.6,.95));
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.ASK_ASSISTANT));
    }

    @Test public void criticalInterruptionCommandsRemainDistinctFromEmergency() {
        assertEquals(AssistantCommand.Kind.GUIDE_STOP,AssistantCommand.parse("i got it").kind);
        assertEquals(AssistantCommand.Kind.STOP_READING,AssistantCommand.parse("stop reading").kind);
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("stop speaking").kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos").kind);
        assertTrue(VoiceCommandPolicy.canInterruptPending("stop camera","open camera",true));
        assertTrue(VoiceCommandPolicy.canInterruptPending("camera off","open camera",true));
    }
}
