package org.blindassist.core;

/** Only reversible, complete controls may run before the recognizer ends an utterance. */
public final class VoiceCommandPolicy {
    private VoiceCommandPolicy() { }
    public static boolean fast(AssistantCommand.Kind kind) {
        switch(kind) {
            case CAMERA: case PAUSE: case READING: case SETTINGS: case SOS:
            case OPEN_LOCATION: case SHOW_LOCATION: case HOME_ADDRESS: case GUIDE: case CANCEL:
            case MUTE: case UNMUTE: case DESCRIBE: case BACK_HOME:
            case START_READING: case STOP_READING: case SNAPSHOT:return true;
            default:return false;
        }
    }
    public static boolean available(AssistantCommand.Kind kind,boolean reader) {
        if(kind==AssistantCommand.Kind.NONE || kind==AssistantCommand.Kind.STOP_READING_MODE
            || kind==AssistantCommand.Kind.DETAILS || kind==AssistantCommand.Kind.HIDE_DETAILS)return false;
        return reader || (kind!=AssistantCommand.Kind.START_READING && kind!=AssistantCommand.Kind.STOP_READING && kind!=AssistantCommand.Kind.SNAPSHOT);
    }
    public static boolean confidence(AssistantCommand.Kind kind,double minimum,double average) {
        if(!Double.isFinite(minimum)||!Double.isFinite(average)||minimum<0||average>1)return false;
        // Speed is reversible, but must wait for a final result: "one" can become "one point five".
        return fast(kind) || kind==AssistantCommand.Kind.SPEED ? minimum>=.35 && average>=.70 : minimum>=.75;
    }
    public static boolean echo(String command,String output,boolean speaking) {
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        if(!speaking || kind==AssistantCommand.Kind.CANCEL || kind==AssistantCommand.Kind.STOP_READING || kind==AssistantCommand.Kind.BACK_HOME)return false;
        String spoken=output==null?"":output.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+"," ");
        return (" "+spoken.trim()+" ").contains(" "+command.trim().toLowerCase(java.util.Locale.ROOT)+" ");
    }
}
