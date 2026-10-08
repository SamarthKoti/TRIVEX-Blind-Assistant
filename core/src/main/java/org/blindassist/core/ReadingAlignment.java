package org.blindassist.core;
/** Text-boundary framing only, not a claim that a complete document was detected. */
public final class ReadingAlignment {
 private ReadingAlignment(){}
 public static String guidance(int left,int top,int right,int bottom,int width,int height,int lines,double lineHeight){
  if(width<=0||height<=0||lines<2)return "";
  if(left<width*.015||right>width*.985||top<height*.015||bottom>height*.985)return "Text is near the edge. Move back slightly.";
  if(lineHeight>0&&lineHeight<12)return "Move closer to the text.";
  return "";
 }
}
