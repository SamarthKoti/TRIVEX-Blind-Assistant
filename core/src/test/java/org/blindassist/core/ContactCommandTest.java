package org.blindassist.core;
import org.junit.Test;
import static org.junit.Assert.*;
public class ContactCommandTest {
    @Test public void closeAndCloseCameraBothPauseDetection() {
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("close").kind);
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("close camera").kind);
        for(String s:new String[]{"pause camera","stop detection"})assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse(s).kind);
    }
    @Test public void spokenAndFormattedPhoneNumbersShareValidation() {
        assertEquals("+919876543210",AssistantCommand.parse("add phone number plus nine one nine eight seven six five four three two one zero").value);
        assertEquals("+918217816641",AssistantCommand.parse("change phone number plus nine one eight two one seven eight one six six four one").value);
        assertEquals("+919876543210",AssistantCommand.parse("add phone number +91 98765-43210").value);
    }
    @Test public void editingAndSavingAreSeparateCommands() {
        assertEquals(AssistantCommand.Kind.EDIT_CONTACT,AssistantCommand.parse("add phone number 9876543210").kind);
        assertEquals(AssistantCommand.Kind.EDIT_CONTACT,AssistantCommand.parse("change phone number 9876543210").kind);
        assertEquals(AssistantCommand.Kind.SAVE_CONTACT,AssistantCommand.parse("save contact").kind);
        assertEquals(AssistantCommand.Kind.CONTACT,AssistantCommand.parse("set emergency number nine eight seven six five four three two one zero").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.EDIT_CONTACT));
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.SAVE_CONTACT));
    }
    @Test public void invalidNumbersGiveAnEditableErrorNotAnUnrelatedAction() {
        for(String number:new String[]{"one two","1234567890123456","plus plus 9876543210","call mom 9876543210","one cat two three four five six seven eight","surplus9876543210"}) {
            AssistantCommand c=AssistantCommand.parse("add phone number "+number);
            assertEquals(AssistantCommand.Kind.EDIT_CONTACT,c.kind);assertEquals("",c.value);
        }
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("do not save contact").kind);
    }
}
