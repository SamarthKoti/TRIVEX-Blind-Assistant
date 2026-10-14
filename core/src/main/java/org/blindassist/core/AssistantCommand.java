package org.blindassist.core;
import java.util.*;

/** Exact grammar; English control phrases are independent of spoken output language. */
public final class AssistantCommand {
    public enum Kind { NONE, FEATURES, GUIDE, GUIDE_STOP, CAMERA, PAUSE, READING, START_READING, SNAPSHOT, STOP_READING, STOP_READING_MODE, BACK_HOME, SETTINGS, SOS, OPEN_LOCATION, SHOW_LOCATION, SET_HOME_LOCATION, HOME_ADDRESS, EMERGENCY, CALL, LOCATION, CANCEL, MUTE, UNMUTE, LANGUAGE, SPEED, SPEED_UP, SPEED_DOWN, CONTACT, EDIT_CONTACT, ADD_PHONE_NUMBER, CHANGE_PHONE_NUMBER, SAVE_CONTACT, DETAILS, HIDE_DETAILS, DESCRIBE, VOICE_OFF, STOP_SPEAKING, ASK_ASSISTANT, CALL_CONTACT, ENABLE_CONTACT_CALLING, CONFIRM_CONTACT_CALL, CANCEL_CONTACT_CALL }
    public final Kind kind;
    public final String value;
    private AssistantCommand(Kind kind,String value) { this.kind=kind; this.value=value; }
    private static AssistantCommand of(Kind kind) { return new AssistantCommand(kind,""); }
    /** Short contact replies are aliases only while the confirmation dialog owns them. */
    public static AssistantCommand parse(String raw,boolean contactConfirmationPending) {
        if(contactConfirmationPending && raw!=null) {
            String reply=raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
            if(reply.equals("confirm"))return of(Kind.CONFIRM_CONTACT_CALL);
            if(reply.equals("cancel"))return of(Kind.CANCEL_CONTACT_CALL);
        }
        return parse(raw);
    }
    public static AssistantCommand parse(String raw) {
        if(raw==null) return of(Kind.NONE);
        StringBuilder normalized=new StringBuilder();
        boolean space=false;
        for(char c:raw.toLowerCase(Locale.ROOT).toCharArray()) {
            if(Character.isWhitespace(c)||Character.isSpaceChar(c)) { space=normalized.length()>0; }
            else { if(space)normalized.append(' ');normalized.append(c);space=false; }
        }
        String s=CommandRegistry.canonical(normalized.toString());
        switch(s) {
            case "speed up": return of(Kind.SPEED_UP);
            case "slow down": return of(Kind.SPEED_DOWN);
            case "how to use": return of(Kind.GUIDE);
            case "ask assistant": return of(Kind.ASK_ASSISTANT);
            case "call contact": case "enable contact calling": return of(Kind.ENABLE_CONTACT_CALLING);
            case "confirm call": case "yes": return of(Kind.CONFIRM_CONTACT_CALL);
            case "cancel call": case "no": return of(Kind.CANCEL_CONTACT_CALL);
            // The English Vosk vocabulary omits the app name and returns only the final word.
            case "trivex features": case "trivex feature": case "features": case "feature": return of(Kind.FEATURES);
            case "i got it": return of(Kind.GUIDE_STOP);
            case "open object detection mode": case "open camera": case "start camera": return of(Kind.CAMERA);
            case "pause camera": case "close": case "close camera": case "stop detection": case "stop camera": case "camera off": return of(Kind.PAUSE);
            case "save contact": return of(Kind.SAVE_CONTACT);
            case "add phone number": return of(Kind.ADD_PHONE_NUMBER);
            case "change phone number": return of(Kind.CHANGE_PHONE_NUMBER);
            case "start reading": return of(Kind.START_READING);
            case "take snapshot": case "click photo": return of(Kind.SNAPSHOT);
            case "back to home": return of(Kind.BACK_HOME);
            case "stop reading mode": return of(Kind.STOP_READING_MODE);
            case "stop reading": return of(Kind.STOP_READING);
            case "reading mode": case "start reading mode": case "open reading mode": return of(Kind.READING);
            case "open settings": return of(Kind.SETTINGS);
            case "open sos": case "open s o s": return of(Kind.SOS);
            case "my home address": return of(Kind.HOME_ADDRESS);
            case "open location": return of(Kind.OPEN_LOCATION);
            case "current location": case "location": return of(Kind.SHOW_LOCATION);
            case "set home location": return of(Kind.SET_HOME_LOCATION);
            case "emergency": return of(Kind.EMERGENCY);
            case "emergency call": case "ess oh ess call": case "sos call": case "s o s call": return of(Kind.CALL);
            case "emergency location": case "ess oh ess location": case "sos location": case "s o s location": return of(Kind.LOCATION);
            case "cancel": case "cancel sos": case "cancel s o s": return of(Kind.CANCEL); case "stop": case "got it": case "enough": case "stop speaking": return of(Kind.STOP_SPEAKING);
            case "auto off": case "mute automatic alerts": case "mute alerts": return of(Kind.MUTE);
            case "auto on": case "enable automatic alerts": case "unmute alerts": return of(Kind.UNMUTE);
            case "show performance details": return of(Kind.DETAILS);
            case "hide performance details": return of(Kind.HIDE_DETAILS);
            case "describe surroundings": return of(Kind.DESCRIBE);
            case "disable voice activation": return of(Kind.VOICE_OFF);
        }
        if(s.startsWith("call ")) {
            String name=ContactCallPolicy.name(s.substring(5));
            if(!name.isEmpty() && !name.endsWith(" now") && !name.endsWith(" please")
                && s.equals("call "+name))return new AssistantCommand(Kind.CALL_CONTACT,name);
        }
        if(s.startsWith("change the language to ") || s.startsWith("change language to ")) {
            String name=s.substring(s.indexOf(" to ")+4);
            String[] names={"english","hindi","kannada","marathi","telugu","telgu","canada","three"};
            String[] codes={"en","hi","kn","mr","te","te","kn","kn"};
            for(int i=0;i<names.length;i++) if(name.equals(names[i])) return new AssistantCommand(Kind.LANGUAGE,codes[i]);
        }
        if(s.startsWith("fix to")) {
            String speed=s.substring(6).trim().replaceFirst("\\s*(?:times|x|ex)$","").trim();
            Map<String,String> words=new HashMap<>();
            words.put("one","1.0"); words.put("one point five","1.5"); words.put("two","2.0"); words.put("zero point seven five","0.75"); words.put("one point two five","1.25");
            speed=words.getOrDefault(speed,speed);
            try { float rate=Float.parseFloat(speed); if(isRate(rate)) return new AssistantCommand(Kind.SPEED,Float.toString(rate)); }
            catch(NumberFormatException ignored) { }
        }
        for(String prefix:new String[]{"add phone number","change phone number"}) {
            if(s.equals(prefix) || s.startsWith(prefix+" "))
                return new AssistantCommand(Kind.EDIT_CONTACT,normalizeSpokenPhone(s.substring(prefix.length()).trim()));
        }
        if(s.startsWith("set emergency number ")) {
            String number=normalizeSpokenPhone(s.substring(21));
            if(!number.isEmpty()) return new AssistantCommand(Kind.CONTACT,number);
        }
        return of(Kind.NONE);
    }
    public static boolean isRate(float value) { return value==.75f || value==1f || value==1.25f || value==1.5f || value==2f; }
    public static float relativeRate(float current,boolean faster) {
        if(faster)return current<1f?1f:current<1.5f?1.5f:2f;
        return current>1.5f?1.5f:current>1f?1f:.75f;
    }
    public static String normalizeSpokenPhone(String raw) {
        if(raw==null)return "";
        String number=raw.toLowerCase(Locale.ROOT).trim();
        String[] names={"zero","one","two","three","four","five","six","seven","eight","nine"};
        for(int i=0;i<names.length;i++)number=number.replaceAll("\\b"+names[i]+"\\b",Integer.toString(i));
        return normalizePhone(number.replaceAll("\\bplus\\b","+").replaceAll("\\s+"," "));
    }
    public static String normalizePhone(String raw) {
        if(raw==null) return "";
        String result=raw.replaceAll("[ ()-]","");
        return result.matches("\\+?[0-9]{8,15}") ? result : "";
    }
}
