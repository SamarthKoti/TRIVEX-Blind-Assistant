package org.blindassist.app.ui;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
/** Proportional blue lighting matching the browser; independent of device density. */
public final class AuroraDrawable extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader base,upper,lower;
    @Override protected void onBoundsChange(Rect b) {
        float w=Math.max(1,b.width()),h=Math.max(1,b.height());
        base=new LinearGradient(0,0,w,h,new int[]{0xFF011347,0xFF08379C,0xFF021F69},new float[]{0,.53f,1},Shader.TileMode.CLAMP);
        upper=new RadialGradient(.85f*w,.15f*h,Math.max(w,h)*.7f,new int[]{0x70387BE4,0x00387BE4},null,Shader.TileMode.CLAMP);
        lower=new RadialGradient(.08f*w,.85f*h,Math.max(w,h)*.65f,new int[]{0x551651B6,0x001651B6},null,Shader.TileMode.CLAMP);
    }
    @Override public void draw(@NonNull Canvas canvas) { for(Shader shader:new Shader[]{base,upper,lower}) { paint.setShader(shader);canvas.drawRect(getBounds(),paint); } }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha);invalidateSelf(); }
    @Override public void setColorFilter(@Nullable ColorFilter filter) { paint.setColorFilter(filter);invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
