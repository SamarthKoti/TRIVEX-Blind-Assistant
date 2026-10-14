package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class CommandGuideTest {
    @Test public void everyGuidePhraseIsSupported() {
        for(CommandGuide.Entry entry:CommandGuide.ENTRIES) {
            AssistantCommand.Kind kind=AssistantCommand.parse(entry.command.replace("[phone number]","9876543210")).kind;
            assertNotEquals(entry.command,AssistantCommand.Kind.NONE,kind);
            assertNotEquals(AssistantCommand.Kind.DETAILS,kind);
            assertNotEquals(AssistantCommand.Kind.HIDE_DETAILS,kind);
            assertTrue(CommandGuide.spoken().contains(entry.purpose));
        }
    }
    @Test public void readingCommandsAppearInVisualAndAudioGuide() {
        for(String command:new String[]{"open reading mode","start reading","stop reading","take snapshot","click photo","back to home"}) {
            assertTrue(CommandGuide.ENTRIES.stream().anyMatch(e -> e.command.equals(command)));
            assertTrue(CommandGuide.spoken().contains("Say "+command+"."));
        }
    }
    @Test public void guideCommandIsExact() {
        assertEquals(AssistantCommand.Kind.GUIDE,AssistantCommand.parse(" HOW TO USE ").kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not how to use").kind);
    }
    @Test public void currentContactAndCameraCommandsMatchAudioGuide() {
        for(String command:new String[]{"add phone number","change phone number","save contact","close","open location","fix to one point five x"}) {
            assertTrue(CommandGuide.ENTRIES.stream().anyMatch(e -> e.command.equals(command)));
            assertTrue(CommandGuide.spoken().contains("Say "+command+"."));
        }
        assertTrue(CommandGuide.ENTRIES.stream().anyMatch(e -> e.command.equals("close camera")));
        assertTrue(CommandGuide.spoken().contains("wait for the prompt to finish"));
    }
    @Test public void featureDisplayAndAudioMatch() {
        for(String language:new String[]{"en","hi","kn","mr","te"}) {
            assertEquals(6,FeatureGuide.entries(language).size());
            for(CommandGuide.Entry entry:FeatureGuide.entries(language)) {
                assertTrue(FeatureGuide.spoken(language).contains(entry.command));
                assertTrue(FeatureGuide.spoken(language).contains(entry.purpose));
            }
        }
    }
    @Test public void featureAliasesAndGuideInterruption() {
        assertEquals(AssistantCommand.Kind.FEATURES,AssistantCommand.parse("TRIVEX features").kind);
        for(String language:new String[]{"hi","kn","mr","te"}) {
            assertTrue(CommandGuide.entries(language).stream().anyMatch(e -> AssistantCommand.parse(e.command).kind==AssistantCommand.Kind.GUIDE));
            for(java.util.Map.Entry<String,String> entry:CommandRegistry.phrases(language).entrySet())
                if(entry.getValue().equals("trivex features"))assertEquals(AssistantCommand.Kind.FEATURES,AssistantCommand.parse(entry.getKey()).kind);
        }
        assertEquals(AssistantCommand.Kind.GUIDE_STOP,AssistantCommand.parse("i got it").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.GUIDE_STOP));
        assertFalse(VoiceCommandPolicy.echo("i got it","Say I got it to stop the guide",true));
        assertEquals(AssistantCommand.Kind.STOP_READING,AssistantCommand.parse("stop reading").kind);
    }
    @Test public void englishVoskFeatureNameFallback() {
        for(String phrase:new String[]{"trivex feature","trivex features","feature","features"})
            assertEquals(AssistantCommand.Kind.FEATURES,AssistantCommand.parse(phrase).kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("some random features").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.FEATURES));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.FEATURES,.5,.83));
        assertTrue(VoiceCommandPolicy.confidence(AssistantCommand.Kind.FEATURES,.9,.95));
    }
    @Test public void guideAcknowledgementInFiveLanguages() {
        String[] phrases={"I got it","समझ गया","ಅರ್ಥ ಆಯಿತು","समजलं","అర్థమైంది"};
        String[] languages={"en","hi","kn","mr","te"};
        for(int i=0;i<phrases.length;i++) {
            assertEquals(AssistantCommand.Kind.GUIDE_STOP,AssistantCommand.parse(phrases[i]).kind);
            if(i>0)assertEquals("i got it",CommandRegistry.nativeCanonical(phrases[i],languages[i]));
            assertTrue(CommandGuide.spoken(languages[i]).contains(phrases[i].toLowerCase(java.util.Locale.ROOT)));
        }
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("stop").kind);
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("got it").kind);
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("enough").kind);
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("stop speaking").kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos").kind);
        assertEquals(AssistantCommand.Kind.STOP_READING,AssistantCommand.parse("stop reading").kind);
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("stop detection").kind);
    }
    @Test public void guideInterruptionAfterNarration() {
        assertEquals("i got it",GuideVoiceControl.command("camera describes objects i got it","en"));
        assertEquals("i got it",GuideVoiceControl.command("कुछ शब्द समझ गया","hi"));
        assertEquals("",GuideVoiceControl.command("not i got it","en"));
        assertEquals("",GuideVoiceControl.command("i got it wrong","en"));
        assertEquals("",GuideVoiceControl.command("random words","en"));
    }
}
