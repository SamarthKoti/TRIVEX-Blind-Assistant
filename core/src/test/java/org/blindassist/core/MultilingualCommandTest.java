package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class MultilingualCommandTest {
    @Test public void allProvidedTranslationsUseExistingActions() {
        for(String language:new String[]{"hi","kn","mr","te"}) {
            assertEquals(37,CommandRegistry.phrases(language).size());
            for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet()) {
                String suffix=entry.getValue().equals("set emergency number")?" +91 9876543210":"";
                AssistantCommand expected=AssistantCommand.parse(entry.getValue()+suffix);
                AssistantCommand actual=AssistantCommand.parse(entry.getKey()+suffix);
                assertNotEquals(entry.getKey(),AssistantCommand.Kind.NONE,actual.kind);
                assertEquals(entry.getKey(),expected.kind,actual.kind);
                assertEquals(entry.getKey(),expected.value,actual.value);
            }
        }
    }
    @Test public void cameraAndUnicodeWhitespace() {
        for(String text:new String[]{"open camera","कैमरा खोलो","ಕ್ಯಾಮೆರಾ ತೆರೆ","कॅमेरा उघडा","కెమెరా తెరువు","  कैमरा\u00a0खोलो  "})
            assertEquals(AssistantCommand.Kind.CAMERA,AssistantCommand.parse(text).kind);
        assertEquals(AssistantCommand.Kind.BACK_HOME,AssistantCommand.parse("ಹೋಮ್‌ಗೆ ಹೋಗು").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("कैमरा खोलो please").kind);
    }
    @Test public void allRelativeTransitions() {
        float[] current={.75f,1f,1.25f,1.5f,2f},up={1f,1.5f,1.5f,2f,2f},down={.75f,.75f,1f,1f,1.5f};
        for(int i=0;i<current.length;i++) {
            assertEquals(up[i],AssistantCommand.relativeRate(current[i],true),0);
            assertEquals(down[i],AssistantCommand.relativeRate(current[i],false),0);
        }
        assertEquals(AssistantCommand.Kind.SPEED_UP,AssistantCommand.parse("speed up").kind);
        assertEquals(AssistantCommand.Kind.SPEED_DOWN,AssistantCommand.parse("slow down").kind);
    }
    @Test public void exactSpeedsAndEnglishWorkaroundsPreserved() {
        String[] words={"zero point seven five","one","one point two five","one point five","two"};
        float[] rates={.75f,1f,1.25f,1.5f,2f};
        for(int i=0;i<words.length;i++)for(String suffix:new String[]{""," times"," x"," ex"}) {
            AssistantCommand cmd=AssistantCommand.parse("fix to "+words[i]+suffix);
            assertEquals(AssistantCommand.Kind.SPEED,cmd.kind);
            assertEquals(rates[i],Float.parseFloat(cmd.value),0);
        }
        for(String alias:new String[]{"canada","three"})assertEquals("kn",AssistantCommand.parse("change language to "+alias).value);
        assertEquals("",AssistantCommand.parse("फोन नंबर जोड़ो").value);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("इमरजेंसी नंबर सेट करो nonsense").kind);
    }
}
