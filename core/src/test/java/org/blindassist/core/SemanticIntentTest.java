package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class SemanticIntentTest {
    @Test public void fixedCommandsAlwaysBypassModel() {
        for(String text:new String[]{"open camera","कैमरा खोलो","ಕ್ಯಾಮೆರಾ ತೆರೆ","कॅमेरा उघडा","కెమెరా తెరువు","emergency","save contact"})
            assertEquals(text,SemanticCommandRouter.resolve(text,t->{throw new AssertionError("Fixed reached semantic model");}).command);
    }
    @Test public void criticalKindsNeverBecomeSemanticActions() {
        for(AssistantCommand.Kind kind:AssistantCommand.Kind.values()) {
            if(!SemanticIntentPolicy.command(kind).isEmpty())continue;
            assertFalse(SemanticIntentPolicy.decide(kind,1,0,.8,.1).confident);
            assertEquals("",SemanticCommandRouter.resolve("an unknown request",t->new IntentResult(kind,1,0,true,true)).command);
        }
    }
    @Test public void thresholdsAndInvalidInputFailClosed() {
        assertFalse(SemanticIntentPolicy.decide(AssistantCommand.Kind.CAMERA,.94,.939,.925,.01).confident);
        assertFalse(SemanticIntentPolicy.decide(AssistantCommand.Kind.CAMERA,.8,.6,.925,.01).confident);
        assertTrue(SemanticIntentPolicy.decide(AssistantCommand.Kind.CAMERA,.96,.9,.925,.01).confident);
        assertFalse(SemanticIntentPolicy.decide(AssistantCommand.Kind.CAMERA,Double.NaN,0,.925,.01).confident);
        assertFalse(SemanticIntentPolicy.validText(null));assertFalse(SemanticIntentPolicy.validText(" "));assertFalse(SemanticIntentPolicy.validText("[unk]"));
    }
}
