package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceCommandPolicyTest {
    @Test public void reversibleCommandsCanRunEarly() {
        for(String text:new String[]{"open camera","open reading mode","open settings","my home address","how to use","cancel","auto on","auto off","describe surroundings","back to home","start reading","stop reading","take snapshot"})assertTrue(text,VoiceCommandPolicy.fast(AssistantCommand.parse(text).kind));
    }
    @Test public void sensitiveAndAmbiguousPrefixesWaitForFinalResult() {
        for(String text:new String[]{"open s o s","emergency","emergency call","sos location","set home location","set emergency number 9876543210","fix to one","change language to hindi","disable voice activation"})assertFalse(text,VoiceCommandPolicy.fast(AssistantCommand.parse(text).kind));
    }
    @Test public void contextRejectsUnsupportedAndRetiredCommands() {
        for(AssistantCommand.Kind kind:new AssistantCommand.Kind[]{AssistantCommand.Kind.NONE,AssistantCommand.Kind.STOP_READING_MODE,AssistantCommand.Kind.DETAILS,AssistantCommand.Kind.HIDE_DETAILS})assertFalse(VoiceCommandPolicy.available(kind,true));
        assertFalse(VoiceCommandPolicy.available(AssistantCommand.Kind.SNAPSHOT,false));assertTrue(VoiceCommandPolicy.available(AssistantCommand.Kind.SNAPSHOT,true));
    }
    @Test public void safeCommandsTolerateOneWeakWordButSensitiveCommandsDoNot() {
        assertTrue(VoiceCommandPolicy.confidence(AssistantCommand.Kind.UNMUTE,.33,.58));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CALL,.33,.58));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.SAVE_CONTACT,.33,.58));
        assertTrue(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CAMERA,.55,.8));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.EMERGENCY,.55,.8));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CAMERA,.2,.8));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CAMERA,Double.NaN,.8));
    }
    @Test public void ownGuideCannotTriggerCommandsButUserCanInterrupt() {
        assertTrue(VoiceCommandPolicy.echo("open camera","Say open camera to see objects.",true));
        assertFalse(VoiceCommandPolicy.echo("stop speaking","Say stop speaking.",true));
        assertFalse(VoiceCommandPolicy.echo("open camera","A chair is ahead.",true));
    }
    @Test public void allGuideCommandsAreActionableSomewhere() {
        for(CommandGuide.Entry e:CommandGuide.ENTRIES) {
            AssistantCommand.Kind kind=AssistantCommand.parse(e.command.replace("[phone number]","9876543210")).kind;
            assertTrue(e.command,VoiceCommandPolicy.available(kind,true)||VoiceCommandPolicy.available(kind,false));
        }
    }
    @Test public void locationRequiresConfidentFinalAndCannotInterruptOutput() {
        for(String text:new String[]{"location","current location","open location"}) {
            AssistantCommand.Kind kind=AssistantCommand.parse(text).kind;
            assertFalse(VoiceCommandPolicy.fast(kind));
            assertFalse(VoiceCommandPolicy.confidence(kind,.33,.58));
            assertTrue(VoiceCommandPolicy.confidence(kind,.9,.95));
            for(String output:new String[]{"location","current location","home location","Your address is nearby"})
                assertTrue(VoiceCommandPolicy.echo(text,output,true));
            assertFalse(VoiceCommandPolicy.echo(text,"current location",false));
        }
        for(String text:new String[]{"relocation","the location is here","where is my location"})
            assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse(text).kind);
    }
    @Test public void partialAndFinalExecuteOnceWithoutResettingNextUtterance() {
        VoiceUtterance gate=new VoiceUtterance();
        assertFalse(gate.delivered());gate.acceptPartial();assertTrue(gate.delivered());
        assertTrue(gate.finish());assertFalse(gate.delivered());
        assertFalse(gate.finish()); // First final-only command after the partial is not dropped.
        gate.acceptPartial();gate.clear();assertFalse(gate.finish()); // Reopening starts cleanly.
    }
}
