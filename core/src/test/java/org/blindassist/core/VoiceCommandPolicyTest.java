package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceCommandPolicyTest {
    @Test public void reversibleCommandsCanRunEarly() {
        for(String text:new String[]{"open camera","open reading mode","open settings","open s o s","location","my home address","how to use","cancel","auto on","auto off","describe surroundings","back to home","start reading","stop reading","take snapshot"})assertTrue(text,VoiceCommandPolicy.fast(AssistantCommand.parse(text).kind));
    }
    @Test public void sensitiveAndAmbiguousPrefixesWaitForFinalResult() {
        for(String text:new String[]{"emergency","emergency call","sos location","set home location","set emergency number 9876543210","fix to one","change language to hindi","disable voice activation"})assertFalse(text,VoiceCommandPolicy.fast(AssistantCommand.parse(text).kind));
    }
    @Test public void contextRejectsUnsupportedAndRetiredCommands() {
        for(AssistantCommand.Kind kind:new AssistantCommand.Kind[]{AssistantCommand.Kind.NONE,AssistantCommand.Kind.STOP_READING_MODE,AssistantCommand.Kind.DETAILS,AssistantCommand.Kind.HIDE_DETAILS})assertFalse(VoiceCommandPolicy.available(kind,true));
        assertFalse(VoiceCommandPolicy.available(AssistantCommand.Kind.SNAPSHOT,false));assertTrue(VoiceCommandPolicy.available(AssistantCommand.Kind.SNAPSHOT,true));
    }
    @Test public void safeCommandsTolerateOneWeakWordButSensitiveCommandsDoNot() {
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
            if(e.command.equals("close camera"))continue; // Guide changes are explicitly out of scope.
            assertTrue(e.command,VoiceCommandPolicy.available(AssistantCommand.parse(e.command.replace("[phone number]","9876543210")).kind,true));
        }
    }
}
