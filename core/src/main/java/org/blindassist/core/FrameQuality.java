package org.blindassist.core;
/** Cheap sampled-image quality signals. No inference of a clear walking surface. */
public final class FrameQuality {
 public final double brightness,contrast,edge,motion; public final boolean stable,usable;
 public FrameQuality(double brightness,double contrast,double edge,double motion,boolean hasPrevious) {
  this.brightness=brightness;this.contrast=contrast;this.edge=edge;this.motion=motion;
  stable=hasPrevious&&Double.isFinite(motion)&&motion<12;
  usable=Double.isFinite(brightness)&&brightness>=30&&contrast>=5&&edge>=.35;
 }
 public String guidance(){if(brightness<30)return "More light is needed.";if(brightness>250&&contrast<5)return "Too much glare. Change the phone angle.";if(!stable)return "Hold the phone steady.";if(!usable)return "Text is not clear. Adjust the phone and try again.";return "";}
 public static FrameQuality measure(int[] luma,int width,int[] previous) {
  if(luma==null||width<2||luma.length<width*2||luma.length%width!=0)return new FrameQuality(0,0,0,999,false);
  double sum=0,square=0,edges=0,delta=0;int count=0;
  boolean prior=previous!=null&&previous.length==luma.length;
  for(int i=0;i<luma.length;i++){double x=luma[i];sum+=x;square+=x*x;if(prior)delta+=Math.abs(x-previous[i]);if(i%width>0){edges+=Math.abs(x-luma[i-1]);count++;}if(i>=width){edges+=Math.abs(x-luma[i-width]);count++;}}
  double mean=sum/luma.length;return new FrameQuality(mean,Math.sqrt(Math.max(0,square/luma.length-mean*mean)),edges/count,prior?delta/luma.length:999,prior);
 }
}
