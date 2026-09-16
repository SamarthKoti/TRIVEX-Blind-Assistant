package org.blindassist.core;
/** Immutable reading source plus the last TTS-reported word boundary. */
public final class ReadingPosition {
    private String text="";
    private int position;
    public synchronized void select(String value) {
        if(position<text.length())return; // A paused source owns its position until complete.
        String next=value==null?"":value.trim();
        if(key(next).equals(key(text)))return;
        // Avoid replaying a read page tail that remains at the top of the next camera view.
        String[] oldLines=text.split("\n"),newLines=next.split("\n");int overlap=0;
        for(int count=1;count<=Math.min(oldLines.length,newLines.length);count++) {
            boolean equal=true;
            for(int i=0;i<count;i++)if(!key(oldLines[oldLines.length-count+i]).equals(key(newLines[i])))equal=false;
            if(equal)overlap=count;
        }
        text=next;position=0;
        for(int i=0;i<overlap;i++)position=Math.min(text.length(),position+newLines[i].length()+1);
    }
    private String key(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim(); }
    public synchronized String text() { return text; }
    public synchronized int position() { return position; }
    public synchronized void advance(int offset) { position=Math.max(position,Math.min(text.length(),offset)); }
    public synchronized boolean complete() { return position>=text.length(); }
    public synchronized void clear() { text="";position=0; }
}
