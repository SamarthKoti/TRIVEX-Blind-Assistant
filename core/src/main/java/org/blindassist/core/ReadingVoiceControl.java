package org.blindassist.core;
/** Reading-only interruption phrases can follow microphone pickup of narration. */
public final class ReadingVoiceControl {
    private ReadingVoiceControl() { }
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
