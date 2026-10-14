package org.blindassist.core;

import org.junit.Test;
import static org.junit.Assert.*;
import static org.blindassist.core.ContactVoicePolicy.Decision.*;

public class ContactVoiceConfirmationTest {
    @Test public void promptUsesExactConciseWordingWithoutCountdown() {
        assertEquals("Calling Rahul Sharma. Number ending in 4521. Would you like to make a call? Say confirm or cancel.",
            ContactVoicePolicy.prompt("Rahul Sharma","+91 98765 04521"));
    }
    @Test public void allSixRepliesMapOnlyInTheIntendedContext() {
        for(String text:new String[]{"confirm","confirm call","yes"})
            assertEquals(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,AssistantCommand.parse(text,true).kind);
        for(String text:new String[]{"cancel","cancel call","no"})
            assertEquals(AssistantCommand.Kind.CANCEL_CONTACT_CALL,AssistantCommand.parse(text,true).kind);
        assertEquals(AssistantCommand.Kind.NONE,AssistantCommand.parse("confirm",false).kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel",false).kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos",true).kind);
        assertEquals(AssistantCommand.Kind.CALL,AssistantCommand.parse("emergency call",true).kind);
        assertEquals(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,AssistantCommand.parse("  CONFIRM  ",true).kind);
    }
    @Test public void dedicatedCallConfirmationGrammarKeepsAnUnknownSpeechEscape() {
        assertEquals(7,ContactVoicePolicy.CONFIRMATION_GRAMMAR.size());
        assertTrue(ContactVoicePolicy.CONFIRMATION_GRAMMAR.contains("[unk]"));
        for(String reply:ContactVoicePolicy.REPLIES)
            assertTrue("Missing reply from narrow grammar: "+reply,
                ContactVoicePolicy.CONFIRMATION_GRAMMAR.contains(reply));
        for(String unsafe:new String[]{"open camera","call rahul","cancel sos","ask assistant","stop speaking"})
            assertFalse(ContactVoicePolicy.CONFIRMATION_GRAMMAR.contains(unsafe));
        assertEquals("Calling Vivek. Number ending in 3184. Would you like to make a call? Say confirm or cancel.",
            ContactVoicePolicy.prompt("Vivek","+91 9876503184"));
        assertEquals("Call has been cancelled, no call was made.",ContactConfirmation.CANCELLED);
    }
    @Test public void grammarContainsEveryReplyAndDoesNotAcceptEmbeddedCommands() {
        assertEquals(6,ContactVoicePolicy.REPLIES.size());
        for(String reply:ContactVoicePolicy.REPLIES)assertTrue(ContactVoicePolicy.isReply(reply));
        for(String text:new String[]{"do not confirm","confirm later","cancel sos","please confirm","Calling Rahul","confirm or cancel call"})
            assertEquals(NOT_REPLY,ContactVoicePolicy.decide(text,true,true,false,false,1,1));
    }
    @Test public void promptAndSpeakerTailCannotConfirmOrCancelEvenAtPerfectConfidence() {
        for(String reply:ContactVoicePolicy.REPLIES) {
            assertEquals(reply,SPEAKER_ECHO,ContactVoicePolicy.decide(reply,true,true,true,false,1,1));
            assertEquals(reply,SPEAKER_ECHO,ContactVoicePolicy.decide(reply,true,true,true,true,1,1));
        }
    }
    @Test public void bufferedRepliesCannotPassBeforeFreshMicrophoneSessionIsArmed() {
        for(String reply:ContactVoicePolicy.REPLIES) {
            assertEquals(WAIT_READY,ContactVoicePolicy.decide(reply,true,false,false,false,1,1));
            assertEquals(WAIT_READY,ContactVoicePolicy.decide(reply,true,false,false,true,1,1));
        }
    }
    @Test public void everyPositiveReplyRequiresFinalHighConfidence() {
        for(String reply:new String[]{"confirm","confirm call","yes"}) {
            assertEquals(REQUIRE_FINAL,ContactVoicePolicy.decide(reply,true,true,false,true,1,1));
            assertEquals(LOW_CONFIDENCE,ContactVoicePolicy.decide(reply,true,true,false,false,.89,.99));
            assertEquals(LOW_CONFIDENCE,ContactVoicePolicy.decide(reply,true,true,false,false,.95,.89));
            assertEquals(LOW_CONFIDENCE,ContactVoicePolicy.decide(reply,true,true,false,false,0,0));
            assertEquals(LOW_CONFIDENCE,ContactVoicePolicy.decide(reply,true,true,false,false,Double.NaN,.99));
            assertEquals(CONFIRM,ContactVoicePolicy.decide(reply,true,true,false,false,.90,.95));
        }
    }
    @Test public void cancellationIsReversibleAndNeverSelectsTheDialAction() {
        for(String reply:new String[]{"cancel","cancel call","no"}) {
            assertEquals(CANCEL,ContactVoicePolicy.decide(reply,true,true,false,true,0,0));
            assertEquals(CANCEL,ContactVoicePolicy.decide(reply,true,true,false,false,.30,.60));
            assertEquals(CANCEL,ContactVoicePolicy.decide(reply,true,true,false,false,1,1));
        }
        assertEquals("Call has been cancelled, no call was made.",ContactConfirmation.CANCELLED);
    }
    @Test public void outsideDialogTheExistingCommandPathOwnsAllReplies() {
        for(String reply:ContactVoicePolicy.REPLIES)
            assertEquals(NOT_REPLY,ContactVoicePolicy.decide(reply,false,true,false,false,1,1));
        for(String text:new String[]{"open camera","close camera","open s o s","cancel sos","ask assistant","start reading"})
            assertEquals(AssistantCommand.parse(text).kind,AssistantCommand.parse(text,true).kind);
    }
    @Test public void responseWindowStartsAfterAnnouncementAndFreshReadiness() {
        ContactConfirmation pending=new ContactConfirmation();pending.begin();
        assertFalse(pending.arm(1000,true));
        pending.announcementDone();
        assertFalse(pending.arm(9000,false)); // includes tail and microphone restart
        assertTrue(pending.arm(12000,true));
        assertTrue(pending.canConfirm(19999));
        assertFalse(pending.canConfirm(20000));
        assertTrue(pending.expired(20000));
    }
    @Test public void positiveRecognitionAfterExpiryCannotDialAndCancelClearsWindow() {
        ContactConfirmation pending=new ContactConfirmation();pending.begin();
        pending.announcementDone();pending.arm(1000,true);
        assertEquals(CONFIRM,ContactVoicePolicy.decide("confirm",true,true,false,false,1,1));
        assertFalse(pending.canConfirm(9000)); // Activity independently enforces expiry
        pending.clear();
        assertFalse(pending.canConfirm(1500));
        assertFalse(pending.arm(1500,true));
        pending.begin();assertFalse(pending.canConfirm(1500));
    }
}
