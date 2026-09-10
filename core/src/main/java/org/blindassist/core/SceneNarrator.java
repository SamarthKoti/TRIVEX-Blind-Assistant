package org.blindassist.core;
import java.util.*;
/** Only accepted speech advances timing; unavailable TTS cannot silently consume observations. */
public final class SceneNarrator {
    private long firstFrame=-1,lastSpeech=-1;
    private String spoken="",proposed="";
    public String propose(List<TrackedObject> objects,long now,String language) {
        if(firstFrame<0)firstFrame=now;
        if(lastSpeech>=0 && now-lastSpeech<6000)return null;
        List<TrackedObject> fresh=new ArrayList<>();
        for(TrackedObject o:objects)if(o.seenCount>=2 && now>=o.lastSeenMs && now-o.lastSeenMs<=700)fresh.add(o);
        fresh.sort(Comparator.comparingDouble((TrackedObject o)->o.direction==Direction.CENTER ? -1 : 0).thenComparingDouble(o->-o.detection.box.area()));
        LinkedHashSet<String> sentences=new LinkedHashSet<>();
        for(TrackedObject o:fresh) { sentences.add(LanguageText.object(language,o.detection.label,o.direction));if(sentences.size()==3)break; }
        if(sentences.isEmpty() && now-firstFrame<3000)return null;
        String text=sentences.isEmpty()?LanguageText.empty(language):String.join(" ",sentences);
        if(text.equals(spoken) && (sentences.isEmpty() || now-lastSpeech<18000))return null;
        proposed=text;return text;
    }
    public void accept(long now) { spoken=proposed;lastSpeech=now; }
    public void reset() { firstFrame=-1;lastSpeech=-1;spoken="";proposed=""; }
}
