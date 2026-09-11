package org.blindassist.app.ui;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.*;
import org.blindassist.core.MapCoordinates;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Small north-up map. Only visible tiles are fetched; coordinate selection also works offline. */
public final class LocationMapView extends View implements AutoCloseable {
    public interface Selection { void selected(double latitude,double longitude); }
    private static final int ZOOM=15,COUNT=1<<ZOOM;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Bitmap> tiles=new HashMap<>();
    private final float density,tileSize;
    private double centreX,centreY,currentLat,currentLon,homeLat,homeLon;
    private boolean centred,hasCurrent,hasHome,closed;
    private volatile int generation;
    private Selection selection;
    private float tapX,tapY,downX,downY;
    public LocationMapView(Context context,AttributeSet attrs) {
        super(context,attrs);density=getResources().getDisplayMetrics().density;tileSize=256*density;
        setFocusable(true);setClickable(true);setContentDescription("Location map, north up. Use set home location voice command to save your current GPS position.");
    }
    public boolean hasCentre() { return centred; }
    public void current(double lat,double lon) { currentLat=lat;currentLon=lon;hasCurrent=true;centre(lat,lon); }
    public void home(double lat,double lon) { homeLat=lat;homeLon=lon;hasHome=true;if(!centred)centre(lat,lon);else invalidate(); }
    public void selectHome(Selection selection) { this.selection=selection;requestFocus(); }
    private void centre(double lat,double lon) { centreX=MapCoordinates.x(lon);centreY=MapCoordinates.y(lat);centred=true;loadTiles();invalidate(); }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) { super.onSizeChanged(w,h,oldw,oldh);loadTiles(); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow();loadTiles(); }
    @Override protected void onDetachedFromWindow() { generation++;selection=null;super.onDetachedFromWindow(); }
    private float mapX(double lon) { return (float)(getWidth()/2.0+MapCoordinates.wrappedDelta(MapCoordinates.x(lon),centreX)*COUNT*tileSize); }
    private float mapY(double lat) { return (float)(getHeight()/2.0+(MapCoordinates.y(lat)-centreY)*COUNT*tileSize); }
    private void loadTiles() {
        if(closed || !centred || getWidth()==0)return;
        final int token=++generation;
        tiles.clear();
        int left=(int)Math.floor(centreX*COUNT-getWidth()/(2*tileSize));
        int right=(int)Math.floor(centreX*COUNT+getWidth()/(2*tileSize));
        int top=(int)Math.floor(centreY*COUNT-getHeight()/(2*tileSize));
        int bottom=(int)Math.floor(centreY*COUNT+getHeight()/(2*tileSize));
        for(int x=left;x<=right;x++)for(int y=Math.max(0,top);y<=Math.min(COUNT-1,bottom);y++) {
            final int tx=Math.floorMod(x,COUNT),ty=y;
            final String key=tx+"_"+ty;
            worker.execute(() -> {
                if(token!=generation)return;
                Bitmap bitmap=readTile(tx,ty);
                if(bitmap!=null)post(() -> { if(token==generation && !closed) { tiles.put(key,bitmap);invalidate(); } });
            });
        }
    }
    private Bitmap readTile(int x,int y) {
        File directory=new File(getContext().getCacheDir(),"location-map");
        if(!directory.isDirectory() && !directory.mkdirs())return null;
        File file=new File(directory,ZOOM+"_"+x+"_"+y+".png");
        Bitmap cached=BitmapFactory.decodeFile(file.getPath());
        if(cached!=null && System.currentTimeMillis()-file.lastModified()<7L*24*60*60*1000)return cached;
        HttpURLConnection connection=null;
        try {
            connection=(HttpURLConnection)new URL("https://tile.openstreetmap.org/"+ZOOM+"/"+x+"/"+y+".png").openConnection();
            connection.setRequestProperty("User-Agent","TRIVEX/0.6.1 (org.blindassist.app; Android location map)");
            connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
            if(connection.getResponseCode()!=200)return cached;
            byte[] bytes;
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192];int size;
                while((size=input.read(buffer))!=-1) { output.write(buffer,0,size);if(output.size()>1024*1024)return cached; }
                bytes=output.toByteArray();
            }
            Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
            if(bitmap==null)return cached;
            try(FileOutputStream output=new FileOutputStream(file)) { output.write(bytes); }
            return bitmap;
        } catch(IOException error) { return cached; }
        finally { if(connection!=null)connection.disconnect(); }
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);canvas.drawColor(0xFF082559);
        paint.setColor(0x304D94DD);paint.setStrokeWidth(density);
        for(float x=0;x<getWidth();x+=40*density)canvas.drawLine(x,0,x,getHeight(),paint);
        for(float y=0;y<getHeight();y+=40*density)canvas.drawLine(0,y,getWidth(),y,paint);
        if(centred)for(Map.Entry<String,Bitmap> entry:tiles.entrySet()) {
            String[] xy=entry.getKey().split("_");
            float x=(float)(getWidth()/2.0+MapCoordinates.wrappedDelta(Integer.parseInt(xy[0])/(double)COUNT,centreX)*COUNT*tileSize);
            float y=(float)(getHeight()/2.0+(Integer.parseInt(xy[1])/(double)COUNT-centreY)*COUNT*tileSize);
            paint.setColor(Color.WHITE);canvas.drawBitmap(entry.getValue(),null,new RectF(x,y,x+tileSize,y+tileSize),paint);
        }
        paint.setColor(0xDD082559);canvas.drawRect(0,0,getWidth(),28*density,paint);
        paint.setColor(Color.WHITE);paint.setTextSize(12*getResources().getDisplayMetrics().scaledDensity);
        canvas.drawText(tiles.isEmpty()?"Offline coordinate grid · N ↑":"OpenStreetMap · N ↑",8*density,19*density,paint);
        if(hasCurrent)marker(canvas,mapX(currentLon),mapY(currentLat),"You",0xFF1976D2);
        if(hasHome)marker(canvas,mapX(homeLon),mapY(homeLat),"Home",0xFF247A42);
        if(!centred) { paint.setColor(Color.WHITE);canvas.drawText("Waiting for GPS",12*density,getHeight()/2f,paint); }
    }
    private void marker(Canvas canvas,float x,float y,String label,int color) {
        paint.setColor(Color.WHITE);canvas.drawCircle(x,y,9*density,paint);
        paint.setColor(color);canvas.drawCircle(x,y,6*density,paint);
        float width=paint.measureText(label);paint.setColor(0xEE082559);canvas.drawRect(x-width/2-4*density,y+10*density,x+width/2+4*density,y+29*density,paint);
        paint.setColor(Color.WHITE);canvas.drawText(label,x-width/2,y+24*density,paint);
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(selection==null || !centred)return super.onTouchEvent(event);
        if(event.getAction()==MotionEvent.ACTION_DOWN) { downX=event.getX();downY=event.getY();return true; }
        if(event.getAction()==MotionEvent.ACTION_UP) {
            if(Math.hypot(event.getX()-downX,event.getY()-downY)<ViewConfiguration.get(getContext()).getScaledTouchSlop()) { tapX=event.getX();tapY=event.getY();performClick(); }
            return true;
        }
        return true;
    }
    @Override public boolean performClick() {
        super.performClick();
        if(selection!=null && centred) {
            Selection callback=selection;selection=null;
            callback.selected(MapCoordinates.latitude(centreY+(tapY-getHeight()/2.0)/(COUNT*tileSize)),MapCoordinates.longitude(centreX+(tapX-getWidth()/2.0)/(COUNT*tileSize)));
        }
        return true;
    }
    @Override public void close() { closed=true;generation++;worker.shutdownNow();tiles.clear(); }
}
