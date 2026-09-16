package org.blindassist.core;
/** Keeps a complete usable result during OCR jitter; never merges separate frames. */
public final class ReadingStability {
    private String candidate="",stable="";
    private static String key(String text) { return text.replaceAll("\\s+"," ").trim(); }
    public String accept(String text) {
        String next=text==null?"":text.trim();
        if(next.isEmpty())return stable;
        if(stable.isEmpty() || key(next).equals(key(candidate)) || key(next).equals(key(stable)))stable=next;
        candidate=next;
        return stable;
    }
    public void clear() { candidate="";stable=""; }
}
