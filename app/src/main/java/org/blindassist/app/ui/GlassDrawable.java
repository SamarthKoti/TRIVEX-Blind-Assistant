package org.blindassist.app.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** Native glass surface: translucent body, graduated rim and inset highlights. */
public final class GlassDrawable extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF surface=new RectF();
    private final float density,radius;
    private final boolean panel;
    private Shader body,rim,shine;
    private int opacity=255;
    public GlassDrawable(float density,float radiusDp,boolean panel) {
        this.density=density;this.radius=radiusDp*density;this.panel=panel;
    }
    @Override protected void onBoundsChange(Rect bounds) {
        float inset=density;
        surface.set(bounds.left+inset,bounds.top+inset,bounds.right-inset,bounds.bottom-inset);
        float w=Math.max(1,surface.width()),h=Math.max(1,surface.height());
        body=new LinearGradient(surface.left,surface.top,surface.right,surface.bottom,
            panel?new int[]{0x45C1E4FF,0x0E5684BA,0x254987C0}:new int[]{0x66D5ECFF,0x183C74BC,0x387CAAE3},
            new float[]{0,.55f,1},Shader.TileMode.CLAMP);
        rim=new LinearGradient(surface.left,surface.top,surface.right,surface.bottom,
            new int[]{0xC8EAF7FF,0x48C6E4FF,0x247BB8F7,0x88D2ECFF},new float[]{0,.3f,.65f,1},Shader.TileMode.CLAMP);
        shine=new LinearGradient(0,surface.top,0,surface.top+h*.6f,
            new int[]{0x28FFFFFF,0x08FFFFFF,0x00FFFFFF},new float[]{0,.15f,1},Shader.TileMode.CLAMP);
    }
    @Override public void draw(@NonNull Canvas canvas) {
        if(surface.isEmpty())return;
        float curve=Math.min(radius,surface.height()/2);
        paint.setAlpha(opacity);paint.setStyle(Paint.Style.FILL);paint.setShader(body);
        canvas.drawRoundRect(surface,curve,curve,paint);
        paint.setShader(shine);canvas.drawRoundRect(surface,curve,curve,paint);
        paint.setShader(rim);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.15f*density);
        canvas.drawRoundRect(surface,curve,curve,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
    }
    @Override public void getOutline(@NonNull Outline outline) {
        Rect bounds=getBounds();outline.setRoundRect(bounds,Math.min(radius,bounds.height()/2f));outline.setAlpha(.8f);
    }
    @Override public void setAlpha(int alpha) { opacity=alpha;invalidateSelf(); }
    @Override public void setColorFilter(@Nullable ColorFilter filter) { paint.setColorFilter(filter);invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
