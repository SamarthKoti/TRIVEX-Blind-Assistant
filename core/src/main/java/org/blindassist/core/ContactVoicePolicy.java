package org.blindassist.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Dialog-scoped responses bypass generic command deduplication, never the safety gates. */
public final class ContactVoicePolicy {
    private ContactVoicePolicy() {}
    public static final List<String> REPLIES=Collections.unmodifiableList(Arrays.asList(
        "confirm","confirm call","yes","cancel","cancel call","no"));
    // The Vosk session for an armed call prompt must not compete with camera,
    // navigation, SOS, contact names, or number-dictation grammar. Keep [unk] so
    // unrelated/background speech can be rejected rather than forced to a reply.
    public static final List<String> CONFIRMATION_GRAMMAR=Collections.unmodifiableList(Arrays.asList(
        "confirm","confirm call","yes","cancel","cancel call","no","[unk]"));
    public enum Decision { NOT_REPLY, WAIT_READY, SPEAKER_ECHO, REQUIRE_FINAL, LOW_CONFIDENCE, CONFIRM, CANCEL }

    public static String prompt(String name,String number) {
        return "Calling "+name+". Number ending in "+ContactCallPolicy.lastFour(number)
            +". Would you like to make a call? Say confirm or cancel.";
    }
    public static boolean isReply(String raw) {
        if(raw==null)return false;
        return REPLIES.contains(raw.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+"," "));
    }
    public static Decision decide(String raw,boolean pending,boolean ready,boolean recentSpeech,
                                  boolean partial,double minimum,double average) {
        if(!pending || !isReply(raw))return Decision.NOT_REPLY;
        if(recentSpeech)return Decision.SPEAKER_ECHO;
        if(!ready)return Decision.WAIT_READY;
        AssistantCommand.Kind kind=AssistantCommand.parse(raw,true).kind;
        // A partial cancellation is reversible; a partial approval must never dial.
        if(kind==AssistantCommand.Kind.CANCEL_CONTACT_CALL && partial)return Decision.CANCEL;
        if(partial)return Decision.REQUIRE_FINAL;
        if(!VoiceCommandPolicy.confidence(kind,minimum,average))return Decision.LOW_CONFIDENCE;
        return kind==AssistantCommand.Kind.CONFIRM_CONTACT_CALL?Decision.CONFIRM:Decision.CANCEL;
    }
}
