package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class ContactCallingTest {
    @Test public void contactNameRequiresExactSafeCommand() {
        assertEquals(AssistantCommand.Kind.CALL_CONTACT,AssistantCommand.parse("call Rahul").kind);
        assertEquals("rahul",AssistantCommand.parse("call Rahul").value);
        assertEquals("rahul sharma",AssistantCommand.parse("call Rahul Sharma").value);
        for(String phrase:new String[]{"please call Rahul","don't call Rahul","calling Rahul","call 9999999999","call","call Rahul now"})
            assertEquals(phrase,AssistantCommand.Kind.NONE,AssistantCommand.parse(phrase).kind);
        assertEquals(AssistantCommand.Kind.ENABLE_CONTACT_CALLING,AssistantCommand.parse("call contact").kind);
    }
    @Test public void confirmationNeedsFinalHighConfidenceAndExplicitPendingCall() {
        assertEquals(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,AssistantCommand.parse("yes").kind);
        assertEquals(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,AssistantCommand.parse("confirm call").kind);
        assertEquals(AssistantCommand.Kind.CANCEL_CONTACT_CALL,AssistantCommand.parse("no").kind);
        assertEquals(AssistantCommand.Kind.CANCEL_CONTACT_CALL,AssistantCommand.parse("cancel call").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.CONFIRM_CONTACT_CALL));
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.CALL_CONTACT));
        assertFalse(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,.75,.98));
        assertTrue(VoiceCommandPolicy.confidence(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,.95,.95));
        assertFalse(ContactCallPolicy.pendingValid(1000,31001));
        assertTrue(ContactCallPolicy.pendingValid(1000,31000));
        assertFalse(ContactCallPolicy.pendingValid(0,0));
    }
    @Test public void existingEmergencyActionsAreUnchanged() {
        assertEquals(AssistantCommand.Kind.CALL,AssistantCommand.parse("emergency call").kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos").kind);
        assertEquals(AssistantCommand.Kind.STOP_SPEAKING,AssistantCommand.parse("stop speaking").kind);
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("close").kind);
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("close camera").kind);
    }
    @Test public void phoneNumbersNeverAnnounceFullNumber() {
        assertEquals("4521",ContactCallPolicy.lastFour("+91 98760 04521"));
        assertEquals("",ContactCallPolicy.lastFour("1"));
        assertEquals("rahul sharma",ContactCallPolicy.name("  Rahul  Sharma "));
        assertEquals("jose d souza",ContactCallPolicy.name("José D’Souza"));
        assertEquals("विक्रम शर्मा",ContactCallPolicy.name("विक्रम शर्मा"));
        assertEquals("9876504521",ContactCallPolicy.numberKey("+91 98765 04521"));
        assertEquals("9876504521",ContactCallPolicy.numberKey("98765-04521"));
        assertEquals("4521",ContactCallPolicy.lastFour("+91 98765 04521"));
    }
}
