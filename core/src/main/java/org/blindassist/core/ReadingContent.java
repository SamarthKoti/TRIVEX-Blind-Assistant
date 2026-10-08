package org.blindassist.core;

/** Visible OCR bounds only: COMPLETE_ENOUGH never means the whole physical page is visible. */
public final class ReadingContent {
    public enum Boundary { COMPLETE_ENOUGH, PARTIAL_TOP, PARTIAL_BOTTOM, PARTIAL_LEFT, PARTIAL_RIGHT, UNCERTAIN }
    private ReadingContent() { }
    public static Boundary boundary(int left,int top,int right,int bottom,int width,int height,int lines) {
        if(width<=0||height<=0||lines<1||right<=left||bottom<=top)return Boundary.UNCERTAIN;
        int x=Math.max(2,(int)(width*.015)),y=Math.max(2,(int)(height*.015));
        if(top<=y)return Boundary.PARTIAL_TOP;
        if(bottom>=height-y)return Boundary.PARTIAL_BOTTOM;
        if(left<=x)return Boundary.PARTIAL_LEFT;
        if(right>=width-x)return Boundary.PARTIAL_RIGHT;
        return Boundary.COMPLETE_ENOUGH;
    }
    public static String guidance(Boundary value) {
        // Existing localized framing cue; no unsupported claim about unseen page borders.
        return value==Boundary.COMPLETE_ENOUGH?"":value==Boundary.UNCERTAIN?
            "Text is not clear. Adjust the phone and try again.":"Text is near the edge. Move back slightly.";
    }
}
