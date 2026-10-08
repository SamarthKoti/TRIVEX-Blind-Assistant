package org.blindassist.app.vision;
import android.graphics.Bitmap;import org.blindassist.core.FrameQuality;
/** Worker-only bounded sampling, no bitmap copy or retained full frame. */
public final class FrameQualitySampler {
 private int[] previous;
 public FrameQuality sample(Bitmap image){int w=96,h=96;int[] luma=new int[w*h];for(int y=0;y<h;y++)for(int x=0;x<w;x++){int c=image.getPixel(x*image.getWidth()/w,y*image.getHeight()/h);luma[y*w+x]=(77*((c>>16)&255)+150*((c>>8)&255)+29*(c&255))>>8;}FrameQuality q=FrameQuality.measure(luma,w,previous);previous=luma;return q;}
 public void reset(){previous=null;}
}
