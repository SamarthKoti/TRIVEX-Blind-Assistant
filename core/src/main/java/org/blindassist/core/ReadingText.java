package org.blindassist.core;

import java.util.*;

/** Orders Tesseract text lines without reordering words or stripping script marks. */
public final class ReadingText {
    private ReadingText() { }
    public static final class Word {
        public final String text;
        public final int left;
        public Word(String text,int left) { this.text=text;this.left=left; }
    }
    public static String words(List<Word> input) {
        List<Word> words=new ArrayList<>(input);
        words.sort(Comparator.comparingInt(w->w.left));
        StringBuilder text=new StringBuilder();
        for(Word word:words) {
            if(word.text==null || word.text.trim().isEmpty())continue;
            if(text.length()>0)text.append(' ');
            text.append(word.text.trim());
        }
        return text.toString();
    }
    public static final class Line {
        public final String text;
        public final float confidence;
        public final int left, top, bottom;
        public Line(String text,float confidence,int left,int top,int bottom) {
            this.text=text;this.confidence=confidence;this.left=left;this.top=top;this.bottom=bottom;
        }
    }
    public static String ordered(List<Line> input) {
        List<Line> lines=new ArrayList<>();
        for(Line line:input) {
            if(line.text==null || line.confidence<35)continue;
            String value=line.text.trim();
            value=value.replace("\uFFFD","").trim();
            long letters=value.codePoints().filter(Character::isLetterOrDigit).count();
            long visible=value.codePoints().filter(c -> !Character.isWhitespace(c)).count();
            if(letters==0 || letters*3<visible)continue;
            if(line.confidence<85 && value.length()==1 && value.charAt(0)<128 && Character.isLetter(value.charAt(0))
                && !value.equals("I") && !value.equals("a") && !value.equals("A"))continue;
            lines.add(new Line(value,line.confidence,line.left,line.top,line.bottom));
        }
        lines.sort(Comparator.comparingInt((Line l)->l.top).thenComparingInt(l->l.left));
        // Tesseract may split a physical line into several blocks. Group matching baselines.
        List<Line> ordered=new ArrayList<>();
        for(int start=0;start<lines.size();) {
            int end=start+1;
            Line anchor=lines.get(start);
            while(end<lines.size()) {
                Line next=lines.get(end);
                int overlap=Math.min(anchor.bottom,next.bottom)-Math.max(anchor.top,next.top);
                if(overlap*4<3*Math.max(anchor.bottom-anchor.top,next.bottom-next.top))break;
                end++;
            }
            List<Line> row=new ArrayList<>(lines.subList(start,end));
            row.sort(Comparator.comparingInt(l->l.left));ordered.addAll(row);start=end;
        }
        StringBuilder out=new StringBuilder();
        Line previous=null;
        for(Line line:ordered) {
            String value=line.text.trim().replaceAll("[ \t]+"," ");
            // Remove only overlapping duplicate OCR lines, not intentional repeated lines.
            if(previous!=null && value.equals(previous.text.trim()) && line.top<previous.bottom
                && Math.abs(line.left-previous.left)<8)continue;
            if(out.length()>0) {
                int overlap=Math.min(previous.bottom,line.bottom)-Math.max(previous.top,line.top);
                boolean sameRow=overlap*4>=3*Math.max(previous.bottom-previous.top,line.bottom-line.top);
                out.append(sameRow?' ':'\n');
                if(previous!=null && line.top-previous.bottom>Math.max(1,previous.bottom-previous.top))out.append('\n');
            }
            out.append(value);previous=line;
        }
        return out.toString();
    }
}
