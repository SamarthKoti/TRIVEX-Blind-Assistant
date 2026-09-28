package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class SpeedCommandTest {
    @Test public void allSupportedSpeedsAcceptSpokenXAndTimes(){
        String[] words={"zero point seven five","one","one point two five","one point five","two"};
        String[] values={"0.75","1","1.25","1.5","2"};
        for(int i=0;i<words.length;i++)for(String suffix:new String[]{""," times"," x"," ex"}) {
            AssistantCommand c=AssistantCommand.parse("fix to "+words[i]+suffix);
            assertEquals(AssistantCommand.Kind.SPEED,c.kind);assertEquals(Float.parseFloat(values[i]),Float.parseFloat(c.value),0);
            assertEquals(AssistantCommand.Kind.SPEED,AssistantCommand.parse("fix to "+values[i]+"x").kind);
        }
    }
    @Test public void waitsForFullDecimalButAcceptsModerateFinalConfidence(){
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.SPEED));
        assertTrue(VoiceCommandPolicy.confidence(AssistantCommand.Kind.SPEED,.5,.85));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.SPEED,.2,.85));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.SAVE_CONTACT,.5,.85));
    }
    @Test public void invalidOrIncompleteRatesNeverChangeSpeed(){
        for(String s:new String[]{"fix to one point","fix to three x","fix to one extra","fix today one","fix to xone"})
            assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse(s).kind);
    }
}
