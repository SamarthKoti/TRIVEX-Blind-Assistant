package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class CommandGuideTest {
    @Test public void everyGuidePhraseIsSupported() {
        for(CommandGuide.Entry entry:CommandGuide.ENTRIES) {
            // The task explicitly leaves the Guide unchanged while retiring this phrase.
            if(entry.command.equals("close camera")) { assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse(entry.command).kind);continue; }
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
}
