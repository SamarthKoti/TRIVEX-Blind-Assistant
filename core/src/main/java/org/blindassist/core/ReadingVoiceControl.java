package org.blindassist.core;
/** Reading-only interruption phrases can follow microphone pickup of narration. */
public final class ReadingVoiceControl {
    private ReadingVoiceControl() { }
    /** Reading prompts must not operate the reader. Stop/cancel always remain available. */
    public static boolean echo(String command,String output,boolean recentSpeech) {
        if(!recentSpeech)return false;
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        String text=output==null?"":output.toLowerCase(java.util.Locale.ROOT);
        if(kind==AssistantCommand.Kind.SNAPSHOT)return contains(text,"snapshot","photo","फोटो","ಫೋಟೋ","ఫోటో");
        if(kind==AssistantCommand.Kind.START_READING)return contains(text,"start reading","पढ़ना शुरू","ಓದಲು ಶುರು","वाचायला सुरू","చదవడం ప్రారంభించు");
        if(kind==AssistantCommand.Kind.BACK_HOME)return contains(text,"home","होम","ಹೋಮ್","హోమ్");
        return false;
    }
    private static boolean contains(String text,String... parts){for(String part:parts)if(text.contains(part))return true;return false;}
    /** A pending Start partial must not lock out Stop while speaker echo delays endpointing. */
    public static boolean canInterruptPending(String command,String previous) {
        AssistantCommand.Kind kind=AssistantCommand.parse(command).kind;
        return (kind==AssistantCommand.Kind.STOP_READING || kind==AssistantCommand.Kind.CANCEL || kind==AssistantCommand.Kind.STOP_SPEAKING
            || kind==AssistantCommand.Kind.START_READING || kind==AssistantCommand.Kind.BACK_HOME
            || kind==AssistantCommand.Kind.SNAPSHOT)
            && kind!=AssistantCommand.parse(previous).kind;
    }
    public static String command(String partial) {
        String text=partial==null?"":partial.toLowerCase(java.util.Locale.ROOT).trim().replaceAll("\\s+"," ");
        for(String command:new String[]{"stop reading","back to home","start reading"}) {
            if(text.equals(command) || text.endsWith(" "+command)) {
                if(text.endsWith("not "+command) || text.endsWith("never "+command))return "";
                return command;
            }
        }
        return "";
    }
}
