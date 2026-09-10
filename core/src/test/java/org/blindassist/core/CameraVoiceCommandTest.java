package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class CameraVoiceCommandTest {
    @Test public void acceptsExplicitCompleteCommand() { assertTrue(CameraVoiceCommand.accepts(" OPEN  CAMERA ",.9,true)); }
    @Test public void acceptsStartAlias() { assertTrue(CameraVoiceCommand.accepts("start camera",.8,true)); }
    @Test public void rejectsPartialResult() { assertFalse(CameraVoiceCommand.accepts("open camera",1,false)); }
    @Test public void rejectsNegationAndQuotedPhrases() {
        assertFalse(CameraVoiceCommand.accepts("do not open camera",1,true));
        assertFalse(CameraVoiceCommand.accepts("say open camera",1,true));
    }
    @Test public void rejectsLowOrInvalidConfidence() {
        assertFalse(CameraVoiceCommand.accepts("open camera",.4,true));
        assertFalse(CameraVoiceCommand.accepts("open camera",Double.NaN,true));
        assertFalse(CameraVoiceCommand.accepts("open camera",2,true));
    }
    @Test public void rejectsNullAndUnrelatedSpeech() {
        assertFalse(CameraVoiceCommand.accepts(null,1,true));
        assertFalse(CameraVoiceCommand.accepts("camera",1,true));
    }
}
