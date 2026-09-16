package org.blindassist.core;
import java.util.*;

/** Shared visual and spoken guide to active offline voice phrases. */
public final class CommandGuide {
    public static final class Entry {
        public final String command,purpose;
        Entry(String command,String purpose) { this.command=command;this.purpose=purpose; }
    }
    public static final List<Entry> ENTRIES;
    static {
        List<Entry> list=new ArrayList<>();
        add(list,"Start object detection.","open camera","start camera");
        add(list,"Stop object detection.","pause camera","close camera","stop detection");
        add(list,"Open the reader.","open reading mode","start reading mode","reading mode");
        add(list,"Hear the detected text.","start reading");
        add(list,"Stop the reading and keep the reader open.","stop reading");
        add(list,"Capture a still image for stable reading.","take snapshot","click photo");
        add(list,"Close the reader and return to object detection.","stop reading mode");
        add(list,"Open Settings.","open settings");
        add(list,"Open SOS controls.","open s o s");
        add(list,"Hear your current location.","location","current location");
        add(list,"Save your current location as Home.","set home location");
        add(list,"Hear your saved Home address.","my home address");
        add(list,"Call your trusted contact and send your location by SMS.","emergency");
        add(list,"Call your trusted contact.","s o s call","emergency call");
        add(list,"Speak and text your location to your trusted contact.","s o s location","emergency location");
        add(list,"Stop speech and cancel pending SOS location. Sent messages and calls cannot be recalled.","cancel","cancel s o s","stop speaking");
        add(list,"Mute automatic detection alerts.","auto off","mute automatic alerts","mute alerts");
        add(list,"Enable automatic detection alerts.","auto on","enable automatic alerts");
        add(list,"Describe the current camera observations.","describe surroundings");
        add(list,"Turn off voice activation. Enable it again in Settings.","disable voice activation");
        for(String prefix:new String[]{"change the language to ","change language to "}) {
            for(String language:new String[]{"english","hindi","marathi","telugu"})add(list,"Change spoken output to "+language+".",prefix+language);
            add(list,"Change spoken output to Kannada.",prefix+"three",prefix+"canada");
        }
        for(String speed:new String[]{"zero point seven five","one","one point two five","one point five","two"})
            add(list,"Set voice speed to "+speed+" times.","fix to "+speed,"fix to "+speed+" times");
        add(list,"Save your trusted contact. Say the country code and number digit by digit.","set emergency number [phone number]");
        add(list,"Hear this command guide.","how to use");
        ENTRIES=Collections.unmodifiableList(list);
    }
    private static void add(List<Entry> list,String purpose,String... commands) { for(String command:commands)list.add(new Entry(command,purpose)); }
    public static String spoken() {
        StringBuilder text=new StringBuilder("Here is the TRIVEX guide. Speak commands between announcements. Some commands have alternative phrases.\n");
        for(Entry entry:ENTRIES)text.append("Say ").append(entry.command.replace("[phone number]","followed by your phone number")).append(". ").append(entry.purpose).append('\n');
        return text.toString();
    }
    private CommandGuide() {}
}
