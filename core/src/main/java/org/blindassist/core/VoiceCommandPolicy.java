package org.blindassist.core;

/** Only reversible, complete controls may run before the recognizer ends an utterance. */
public final class VoiceCommandPolicy {
    private VoiceCommandPolicy() { }
    /** Exact controls only: never extract a closing command from narration or a prefix. */
    public static boolean canInterruptPending(String command,String previous,boolean partial) {
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        if(partial && ("close".equals(command) || "stop".equals(command)))return false;
        return (kind==AssistantCommand.Kind.CANCEL_CONTACT_CALL || kind==AssistantCommand.Kind.PAUSE || kind==AssistantCommand.Kind.STOP_SPEAKING
            || kind==AssistantCommand.Kind.GUIDE_STOP)
            && kind!=AssistantCommand.parse(previous).kind;
    }
    public static boolean fast(AssistantCommand.Kind kind) {
        switch(kind) {
            case CAMERA: case PAUSE: case READING: case SETTINGS:
            case HOME_ADDRESS: case GUIDE: case CANCEL: case STOP_SPEAKING:
            case CANCEL_CONTACT_CALL: case MUTE: case UNMUTE: case DESCRIBE: case BACK_HOME:
            case START_READING: case STOP_READING: case SNAPSHOT:return true;
            default:return false;
        }
    }
    public static boolean available(AssistantCommand.Kind kind,boolean reader) {
        if(kind==AssistantCommand.Kind.NONE || kind==AssistantCommand.Kind.STOP_READING_MODE
            || kind==AssistantCommand.Kind.DETAILS || kind==AssistantCommand.Kind.HIDE_DETAILS)return false;
        if(kind==AssistantCommand.Kind.ASK_ASSISTANT)return !reader;
        return reader || (kind!=AssistantCommand.Kind.START_READING && kind!=AssistantCommand.Kind.STOP_READING && kind!=AssistantCommand.Kind.SNAPSHOT);
    }
    public static boolean confidence(AssistantCommand.Kind kind,double minimum,double average) {
        if(!Double.isFinite(minimum)||!Double.isFinite(average)||minimum<0||average>1)return false;
        // Speed is reversible, but must wait for a final result: "one" can become "one point five".
        // Complete reversible commands can tolerate accent/noise; sensitive actions retain their gate.
        // Placing a call must never rely on an uncertain one-word acknowledgement.
        if(kind==AssistantCommand.Kind.CONFIRM_CONTACT_CALL)return minimum>=.90 && average>=.90;
        if(fast(kind))return minimum>=.25 && average>=.55;
        return kind==AssistantCommand.Kind.SPEED ? minimum>=.35 && average>=.70 : minimum>=.75;
    }
    /** Only an explicit spoken request may hand the microphone to Android free-form recognition. */
    public static boolean semanticRequested(AssistantCommand.Kind kind,boolean reader,boolean phoneInput,
                                            boolean recentSpeech,double minimum,double average) {
        return kind==AssistantCommand.Kind.ASK_ASSISTANT && !reader && !phoneInput
            && !recentSpeech && confidence(kind,minimum,average);
    }
    public static boolean echo(String command,String output,boolean speaking) {
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        if(!speaking || kind==AssistantCommand.Kind.CANCEL_CONTACT_CALL || kind==AssistantCommand.Kind.GUIDE_STOP || kind==AssistantCommand.Kind.CANCEL || kind==AssistantCommand.Kind.STOP_SPEAKING || kind==AssistantCommand.Kind.STOP_READING || kind==AssistantCommand.Kind.BACK_HOME)return false;
        // Location is not an interruption: never navigate on recognition of speaker output.
        if(kind==AssistantCommand.Kind.OPEN_LOCATION || kind==AssistantCommand.Kind.SHOW_LOCATION)return true;
        String spoken=output==null?"":output.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+"," ");
        return (" "+spoken.trim()+" ").contains(" "+command.trim().toLowerCase(java.util.Locale.ROOT)+" ");
    }
}
