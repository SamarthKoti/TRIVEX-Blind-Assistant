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
        add(list,"Start object detection.","open camera","start camera","open object detection mode");
        add(list,"Stop object detection.","pause camera","close camera","stop camera","camera off","close","stop detection");
        add(list,"Open the reader.","open reading mode","start reading mode","reading mode");
        add(list,"Hear the detected text.","start reading");
        add(list,"Pause reading. Say start reading to resume.","stop reading");
        add(list,"Capture a still image for stable reading.","take snapshot","click photo");
        add(list,"Return to Home.","back to home");
        add(list,"Open Settings.","open settings");
        add(list,"Open SOS controls.","open s o s");
        add(list,"In SOS, wait for the prompt to finish, then say plus, the country code, and each phone digit. Say save contact afterward.","add phone number");
        add(list,"In SOS, wait for the prompt to finish, then speak the new number digit by digit, including the country code. Say save contact afterward.","change phone number");
        add(list,"Save the number entered in SOS as your trusted contact.","save contact");
        add(list,"Open the Location screen.","open location");
        add(list,"Hear your current location.","location","current location");
        add(list,"Save your current location as Home.","set home location");
        add(list,"Hear your saved Home address.","my home address");
        add(list,"Call your trusted contact and send your location by SMS.","emergency");
        add(list,"Call your trusted contact.","s o s call","emergency call");
        add(list,"Speak and text your location to your trusted contact.","s o s location","emergency location");
        add(list,"Cancel pending SOS actions and stop speech. Sent messages and calls cannot be recalled.","cancel","cancel s o s");
        add(list,"Stop speech only; SOS work is not cancelled.","stop speaking");
        add(list,"Mute automatic detection alerts.","auto off","mute automatic alerts","mute alerts");
        add(list,"Enable automatic detection alerts.","auto on","enable automatic alerts");
        add(list,"Describe the current camera observations.","describe surroundings");
        add(list,"Turn off voice activation. Enable it again in Settings.","disable voice activation");
        for(String prefix:new String[]{"change the language to ","change language to "}) {
            for(String language:new String[]{"english","hindi","marathi","telugu"})add(list,"Change spoken output to "+language+".",prefix+language);
            add(list,"Change spoken output to Kannada.",prefix+"kannada");
        }
        for(String speed:new String[]{"zero point seven five","one","one point two five","one point five","two"})
            add(list,"Set voice speed to "+speed+" times.","fix to "+speed,"fix to "+speed+" times","fix to "+speed+" x");
        add(list,"Save your trusted contact. Say the country code and number digit by digit.","set emergency number [phone number]");
        add(list,"Hear this command guide.","how to use");
        add(list,"Switch to Android speech recognition for an open-ended request. Speak after the listening tone.","ask assistant");
        add(list,"Hear what TRIVEX features do and when to use them.","trivex features");
        add(list,"Stop the spoken guide and keep it open.","i got it");
        add(list,"Increase voice speed one step.","speed up");
        add(list,"Decrease voice speed one step.","slow down");
        ENTRIES=Collections.unmodifiableList(list);
    }
    private static void add(List<Entry> list,String purpose,String... commands) { for(String command:commands)list.add(new Entry(command,purpose)); }
    public static String spoken() {
        StringBuilder text=new StringBuilder("Here is the TRIVEX guide. Some commands have alternative phrases.\n");
        for(Entry entry:ENTRIES)text.append("Say ").append(entry.command.replace("[phone number]","followed by your phone number")).append(". ").append(entry.purpose).append('\n');
        return text.toString();
    }
    public static List<Entry> entries(String language) {
        if("en".equals(language))return ENTRIES;
        List<Entry> entries=new ArrayList<>();
        for(Map.Entry<String,String> phrase:CommandRegistry.phrases(language).entrySet()) {
            for(Entry entry:ENTRIES)if(entry.command.equals(phrase.getValue())||entry.command.equals(phrase.getValue()+" [phone number]")) {
                entries.add(new Entry(phrase.getKey(),SpokenText.localize(language,entry.purpose)));break;
            }
        }
        return Collections.unmodifiableList(entries);
    }
    public static String spoken(String language) {
        if("en".equals(language))return spoken();
        StringBuilder text=new StringBuilder(LanguageText.choose(language,"TRIVEX guide.","यह ट्राइवेक्स का मार्गदर्शन है।","ಇದು ಟ್ರೈವೆಕ್ಸ್ ಮಾರ್ಗದರ್ಶಿ.","हे ट्रायवेक्सचे मार्गदर्शन आहे.","ఇది ట్రైవెక్స్ మార్గదర్శిని."));
        for(Entry entry:entries(language))text.append('\n').append(entry.command).append(". ").append(entry.purpose);
        return text.toString();
    }
    private CommandGuide() {}
}
