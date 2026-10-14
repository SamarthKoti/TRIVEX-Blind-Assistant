package org.blindassist.core;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ContactReliabilityTest {
    @Test public void unknownNameFallbackRequiresAnExplicitConfidentCallPrefix() {
        assertTrue(ContactCallPolicy.needsNameCapture("call [unk]",.90,.95));
        assertFalse(ContactCallPolicy.needsNameCapture("[unk]",1,1));
        assertFalse(ContactCallPolicy.needsNameCapture("call [unk]",.30,.95));
        assertFalse(ContactCallPolicy.needsNameCapture("call [unk]",Double.NaN,.95));
        assertFalse(ContactCallPolicy.needsNameCapture("call Rahul",1,1));
    }
    private ContactDirectory.Phone phone(long id,String name,String number) {
        return new ContactDirectory.Phone(id,name,number,"Mobile");
    }
    @Test public void cancellationByVoiceSurvivesPromptEchoAndPendingUtterance() {
        for(String phrase:Arrays.asList("cancel call","no")) {
            AssistantCommand.Kind kind=AssistantCommand.parse(phrase).kind;
            assertEquals(AssistantCommand.Kind.CANCEL_CONTACT_CALL,kind);
            assertFalse(VoiceCommandPolicy.echo(phrase,"Say cancel call or no",true));
            assertTrue(VoiceCommandPolicy.fast(kind));
            assertTrue(VoiceCommandPolicy.canInterruptPending(phrase,"call Rahul",true));
            assertTrue(VoiceCommandPolicy.confidence(kind,.30,.60));
            assertNotEquals(AssistantCommand.Kind.CONFIRM_CONTACT_CALL,kind);
        }
        assertEquals("Call has been cancelled, no call was made.",ContactConfirmation.CANCELLED);
    }
    @Test public void fullEightSecondsBeginOnlyAfterCompletionAndMicrophoneReady() {
        ContactConfirmation state=new ContactConfirmation();state.begin();
        assertFalse(state.arm(1000,true));
        assertFalse(state.canConfirm(11000)); // long announcement does not consume response time
        state.announcementDone();
        assertFalse(state.arm(12000,false));
        assertTrue(state.arm(15000,true));
        assertTrue(state.canConfirm(15000));
        assertTrue(state.canConfirm(22999));
        assertFalse(state.canConfirm(23000));
        assertTrue(state.expired(23000));
        assertFalse(state.arm(24000,true)); // readiness cannot extend the deadline
        assertTrue(ContactConfirmation.EXPIRED.contains("expired"));
    }
    @Test public void cancelledExpiredAndStaleCompletionCannotDialButNewRequestCan() {
        ContactConfirmation state=new ContactConfirmation();state.begin();
        state.announcementDone();state.arm(1000,true);state.clear();
        state.announcementDone();assertFalse(state.arm(2000,true));
        assertFalse(state.canConfirm(2001));assertFalse(state.expired(99999));
        state.begin();state.announcementDone();state.arm(3000,true);
        assertFalse(state.canConfirm(11000));
        state.clear();state.begin();
        assertFalse(state.canConfirm(12000));
        state.announcementDone();assertTrue(state.arm(12000,true));
        assertTrue(state.canConfirm(12001));
    }
    @Test public void confirmationRemainsFinalAndHighConfidence() {
        AssistantCommand.Kind kind=AssistantCommand.parse("confirm call").kind;
        assertFalse(VoiceCommandPolicy.fast(kind));
        assertFalse(VoiceCommandPolicy.confidence(kind,.89,.99));
        assertFalse(VoiceCommandPolicy.confidence(kind,Double.NaN,.99));
        assertTrue(VoiceCommandPolicy.confidence(kind,.90,.90));
        assertTrue(VoiceCommandPolicy.echo("confirm call","say confirm call",true));
        assertFalse(VoiceCommandPolicy.canInterruptPending("confirm call","call Rahul",true));
    }
    @Test public void duplicatesAndSimilarNamesNeverSelectWrongPerson() {
        List<ContactDirectory.Phone> entries=Arrays.asList(phone(1,"Rahul Sharma","9876500001"),phone(2,"Rahul Sharma","9876500002"));
        assertFalse(ContactDirectory.find(entries,"Rahul Sharma").found());
        assertTrue(ContactDirectory.find(entries,"Rahul").message.startsWith("More than one"));
        assertFalse(ContactDirectory.find(Arrays.asList(phone(1,"Rohan","9876500001")),"Rohit").found());
    }
    @Test public void uniqueWholeWordPartialAndExactName() {
        List<ContactDirectory.Phone> entries=Arrays.asList(phone(1,"Rahul Sharma","9876500001"),phone(2,"Rohan Rao","9876500002"));
        assertTrue(ContactDirectory.find(entries,"Sharma").found());
        assertTrue(ContactDirectory.find(entries,"Rahul").found());
        assertFalse(ContactDirectory.find(entries,"Rah").found());
        assertEquals("9876500002",ContactDirectory.find(entries,"Rohan Rao").number);
    }
    @Test public void distinctNumbersRequireChoiceEvenWithOneMobile() {
        List<ContactDirectory.Phone> entries=Arrays.asList(phone(1,"Rahul","9876500001"),new ContactDirectory.Phone(1,"Rahul","8022223333","Home"));
        ContactDirectory.Match match=ContactDirectory.find(entries,"Rahul");
        assertFalse(match.found());assertEquals(2,match.choices.size());
        assertEquals("8022223333",match.choose(1).number);
        assertTrue(match.choices.get(0).description().endsWith("0001"));
        assertFalse(match.choices.get(0).description().contains("98765"));
    }
    @Test public void equivalentIndianNumbersDeduplicate() {
        List<ContactDirectory.Phone> entries=Arrays.asList(phone(1,"Rahul","+91 98765 00001"),phone(1,"Rahul","9876500001"));
        assertTrue(ContactDirectory.find(entries,"Rahul").found());
        assertFalse(ContactDirectory.find(entries,"Rahul").needsNumberChoice());
    }
    @Test public void hypothesesMustAgreeAndAmbiguityCannotBeOverridden() {
        List<ContactDirectory.Phone> entries=Arrays.asList(phone(1,"Rahul Sharma","9876500001"),phone(2,"Rahul Rao","9876500002"));
        assertFalse(ContactDirectory.findRecognized(entries,Arrays.asList("Rahul Sharma","Rahul Rao")).found());
        assertFalse(ContactDirectory.findRecognized(entries,Arrays.asList("Rahul Sharma","Rahul")).found());
        assertTrue(ContactDirectory.findRecognized(entries,Arrays.asList("call Rahul Sharma","Sharma")).found());
    }
    @Test public void initialsAccentsAndIndicMarksAreConservative() {
        assertTrue(ContactDirectory.find(Arrays.asList(phone(1,"R.K. Sharma","9876500001")),"RK Sharma").found());
        assertTrue(ContactDirectory.find(Arrays.asList(phone(1,"José D’Souza","9876500001")),"Jose D Souza").found());
        assertTrue(ContactDirectory.find(Arrays.asList(phone(1,"विक्रम शर्मा","9876500001")),"विक्रम").found());
        assertFalse(ContactDirectory.find(Arrays.asList(phone(1,"Ravi Kumar","9876500001")),"R K").found());
    }
    @Test public void savedContactsBeyondGrammarLimitRemainSearchable() {
        List<ContactDirectory.Phone> entries=new ArrayList<>();
        for(int i=0;i<10001;i++)entries.add(phone(i,"Person "+i,"9876500001"));
        entries.add(phone(20000,"Zoya Khan","9876500002"));
        assertTrue(ContactDirectory.find(entries,"Zoya").found());
    }
    @Test public void sosAndExistingCommandsRemainIndependent() {
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos").kind);
        assertEquals(AssistantCommand.Kind.CALL,AssistantCommand.parse("emergency call").kind);
        assertEquals(AssistantCommand.Kind.SOS,AssistantCommand.parse("open s o s").kind);
        assertFalse(VoiceCommandPolicy.fast(AssistantCommand.Kind.SOS));
        assertEquals(AssistantCommand.Kind.PAUSE,AssistantCommand.parse("close camera").kind);
        assertEquals(AssistantCommand.Kind.ASK_ASSISTANT,AssistantCommand.parse("ask assistant").kind);
    }
}
