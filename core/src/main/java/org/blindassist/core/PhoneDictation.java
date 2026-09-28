package org.blindassist.core;

/** Collects only explicit phone edits across recognizer endpoint pauses. */
public final class PhoneDictation {
    private String prefix="",number="";
    private long updated;
    public boolean accept(String text,long now) {
        String value=text.trim().toLowerCase(java.util.Locale.ROOT);
        for(String p:new String[]{"add phone number","change phone number"}) {
            if(value.equals(p)||value.startsWith(p+" ")) {
                prefix=p;number=value.substring(p.length()).trim();updated=now;return true;
            }
        }
        if(prefix.isEmpty()||now-updated>30000){clear();return false;}
        // Silence/unknown results after the spoken prompt must not exit phone input.
        if(value.isEmpty() || value.equals("[unk]"))return false;
        if(value.matches("(?:(?:plus|zero|one|two|three|four|five|six|seven|eight|nine|oh)|[+0-9() -])+")) {
            number=(number+" "+value).trim();updated=now;return true;
        }
        if(AssistantCommand.parse(value).kind!=AssistantCommand.Kind.NONE)clear();
        return false;
    }
    public boolean active(){return !prefix.isEmpty();}
    public String command(){return prefix.isEmpty()?"":prefix+" "+number.replaceAll("\\boh\\b","zero");}
    public void clear(){prefix="";number="";}
}
