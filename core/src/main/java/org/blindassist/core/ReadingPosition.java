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
    private String key(String s) { return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]+"," ").trim(); }
    public static boolean samePage(String a,String b) {
        String first=ReadingStability.key(a).toLowerCase(java.util.Locale.ROOT),second=ReadingStability.key(b).toLowerCase(java.util.Locale.ROOT);
        if(first.equals(second))return true;
        java.util.Set<String> x=new java.util.HashSet<>(java.util.Arrays.asList(first.split("\\s+"))),y=new java.util.HashSet<>(java.util.Arrays.asList(second.split("\\s+")));
        if(x.size()<5||y.size()<5)return false;
        int total=x.size()+y.size();x.retainAll(y);return 2.0*x.size()/total>=.85;
    }
    public synchronized void restore(String value,int offset){text=value==null?"":value;position=Math.max(0,Math.min(text.length(),offset));}
    public synchronized String text() { return text; }
    public synchronized int position() { return position; }
    public synchronized void advance(int offset) { position=Math.max(position,Math.min(text.length(),offset)); }
    public synchronized boolean complete() { return position>=text.length(); }
    public synchronized void clear() { text="";position=0; }
}
