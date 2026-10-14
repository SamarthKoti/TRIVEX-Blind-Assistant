package org.blindassist.core;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

/** Runs the production parser/policy/window/action chain with fake Android side effects. */
public class ContactCallActionsTest {
    private static final String NUMBER="9876503184";
    private static final class Flow implements ContactCallActions.Output {
        final ContactConfirmation window=new ContactConfirmation();
        final List<String> calls=new ArrayList<>(),speech=new ArrayList<>(),events=new ArrayList<>();
        ContactDirectory.Match selected=match(1,"Vivek",NUMBER);
        long token;
        int permissions;
        Flow(){window.begin();token=window.token();window.announcementDone();window.arm(10000,true);}
        void reply(String raw,boolean partial,double confidence,boolean ready,boolean speaking,long now,boolean permitted) {
            ContactVoicePolicy.Decision decision=ContactVoicePolicy.decide(raw,selected!=null,ready,speaking,partial,confidence,confidence);
            if(decision==ContactVoicePolicy.Decision.CONFIRM)
                ContactCallActions.confirm(selected,window,token,now,ready,permitted,this);
            else if(decision==ContactVoicePolicy.Decision.CANCEL)ContactCallActions.cancel(window,this);
        }
        public void clearPending(){events.add("clear");selected=null;}
        public void dial(String number){events.add("dial");calls.add(number);}
        public void requestPhonePermission(){events.add("permission");permissions++;}
        public void speakCancellation(String text){events.add("speak");speech.add(text);}
    }
    private static ContactDirectory.Match match(long id,String name,String number) {
        return ContactDirectory.find(Collections.singletonList(new ContactDirectory.Phone(id,name,number,"Mobile")),name);
    }
    private void assertCalls(String phrase) {
        Flow flow=new Flow();flow.reply(phrase,false,.90,true,false,11000,true);
        assertEquals(Collections.singletonList(NUMBER),flow.calls);
        assertEquals(Arrays.asList("clear","dial"),flow.events);
        assertNull(flow.selected);assertFalse(flow.window.canConfirm(11001));
        flow.reply(phrase,false,1,true,false,11002,true);assertEquals(1,flow.calls.size());
    }
    @Test public void confirmInitiatesSelectedCall(){assertCalls("Confirm");}
    @Test public void confirmCallInitiatesSelectedCall(){assertCalls("Confirm call");}
    @Test public void yesInitiatesSelectedCall(){assertCalls("Yes");}
    private void assertCancels(String phrase) {
        for(boolean partial:new boolean[]{true,false}) {
            Flow flow=new Flow();flow.reply(phrase,partial,.90,true,false,11000,true);
            assertCancelled(flow);
            flow.reply("confirm",false,1,true,false,11001,true);assertTrue(flow.calls.isEmpty());
        }
    }
    private void assertCancelled(Flow flow) {
        assertNull(flow.selected);assertFalse(flow.window.canConfirm(11001));
        assertFalse(flow.window.expired(99999));assertTrue(flow.calls.isEmpty());
        assertEquals(Arrays.asList("clear","speak"),flow.events);
        assertEquals(Collections.singletonList("Call has been cancelled, no call was made."),flow.speech);
    }
    @Test public void cancelClearsAndAnnounces(){assertCancels("Cancel");}
    @Test public void cancelCallClearsAndAnnounces(){assertCancels("Cancel call");}
    @Test public void noClearsAndAnnounces(){assertCancels("No");}
    @Test public void cancelButtonUsesSameClearAndSpokenAcknowledgementAction() {
        Flow flow=new Flow();ContactCallActions.cancel(flow.window,flow);assertCancelled(flow);
    }
    @Test public void promptAndTailEchoCannotPerformEitherAction() {
        for(String phrase:ContactVoicePolicy.REPLIES)for(boolean partial:new boolean[]{true,false}) {
            Flow flow=new Flow();flow.reply(phrase,partial,1,true,true,11000,true);
            assertTrue(flow.events.isEmpty());assertNotNull(flow.selected);
        }
    }
    @Test public void incompleteLowConfidenceAndUnreadyConfirmationsCannotDial() {
        for(String phrase:new String[]{"confirm","confirm call","yes"}) {
            Flow flow=new Flow();
            flow.reply(phrase,true,1,true,false,11000,true);
            flow.reply(phrase,false,.89,true,false,11000,true);
            flow.reply(phrase,false,1,false,false,11000,true);
            assertTrue(flow.events.isEmpty());
        }
    }
    @Test public void deadlineRejectsLateFinalEvenBeforeTimeoutCallbackRuns() {
        Flow flow=new Flow();flow.reply("confirm",false,1,true,false,18000,true);
        assertTrue(flow.calls.isEmpty());assertTrue(flow.events.isEmpty());
        assertEquals("Call request expired. No call was made.",ContactConfirmation.EXPIRED);
    }
    @Test public void staleCallbackCannotDialOldOrReplacementRequest() {
        Flow flow=new Flow();long oldToken=flow.token;ContactDirectory.Match old=flow.selected;
        ContactCallActions.cancel(flow.window,flow);
        assertFalse(ContactCallActions.confirm(old,flow.window,oldToken,11000,true,true,flow));
        flow.selected=match(2,"Other Person","9876509999");flow.window.begin();
        flow.window.announcementDone();flow.window.arm(12000,true);
        assertFalse(ContactCallActions.confirm(flow.selected,flow.window,oldToken,13000,true,true,flow));
        assertTrue(flow.calls.isEmpty());
    }
    @Test public void missingPermissionClearsRecipientAndRequiresANewRequest() {
        Flow flow=new Flow();flow.reply("confirm",false,1,true,false,11000,false);
        assertEquals(Arrays.asList("clear","permission"),flow.events);
        assertNull(flow.selected);assertEquals(1,flow.permissions);assertTrue(flow.calls.isEmpty());
        assertEquals("Phone permission granted. Please request the call again and confirm.",ContactCallActions.permissionFeedback(true));
        assertTrue(ContactCallActions.permissionFeedback(false).contains("No call was made."));
        flow.reply("yes",false,1,true,false,12000,true);assertTrue(flow.calls.isEmpty());
    }
    @Test public void duplicateNamesAndUnselectedNumbersCannotDial() {
        List<ContactDirectory.Phone> duplicates=Arrays.asList(new ContactDirectory.Phone(1,"Vivek",NUMBER,"Mobile"),
            new ContactDirectory.Phone(2,"Vivek","9876509999","Mobile"));
        Flow flow=new Flow();flow.selected=ContactDirectory.find(duplicates,"Vivek");
        flow.reply("confirm",false,1,true,false,11000,true);assertTrue(flow.calls.isEmpty());
        List<ContactDirectory.Phone> numbers=Arrays.asList(new ContactDirectory.Phone(1,"Vivek",NUMBER,"Mobile"),
            new ContactDirectory.Phone(1,"Vivek","8022224321","Home"));
        flow.selected=ContactDirectory.find(numbers,"Vivek");
        flow.reply("confirm",false,1,true,false,11000,true);assertTrue(flow.calls.isEmpty());
        flow.selected=flow.selected.choose(1);
        assertTrue(ContactVoicePolicy.prompt(flow.selected.name,flow.selected.number).contains("ending in 4321."));
        flow.reply("confirm",false,1,true,false,11000,true);
        assertEquals(Collections.singletonList("8022224321"),flow.calls);
    }
    @Test public void malformedSelectedNumberCannotDial() {
        Flow flow=new Flow();flow.selected=match(1,"Vivek","12");
        flow.reply("confirm",false,1,true,false,11000,true);assertTrue(flow.events.isEmpty());
    }
    @Test public void genericSosCancelDoesNotBecomeContactCancellation() {
        Flow flow=new Flow();flow.reply("cancel sos",true,1,true,false,11000,true);
        assertTrue(flow.events.isEmpty());
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel sos",true).kind);
        assertEquals(AssistantCommand.Kind.CANCEL,AssistantCommand.parse("cancel",false).kind);
    }
    @Test public void exactPromptContainsNoVisibleOrSpokenCountdown() {
        String prompt=ContactVoicePolicy.prompt("Vivek",NUMBER);
        assertEquals("Calling Vivek. Number ending in 3184. Would you like to make a call? Say confirm or cancel.",prompt);
        assertFalse(prompt.contains("eight"));assertFalse(prompt.contains("seconds"));
    }
}
