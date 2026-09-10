package org.blindassist.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.AttributeSet;
import com.google.android.material.button.MaterialButton;

/** Installs glass after Material's theme initialization so the native tint cannot flatten it. */
public final class GlassButton extends MaterialButton {
    public GlassButton(Context context,AttributeSet attrs) { this(context,attrs,com.google.android.material.R.attr.materialButtonStyle); }
    public GlassButton(Context context,AttributeSet attrs,int style) {
        super(context,attrs,style);
        float density=getResources().getDisplayMetrics().density;
        setBackgroundTintList(null);
        setInsetTop(0);setInsetBottom(0);
        GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(28*density);
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x35D4E9FF),new GlassDrawable(density,28,false),mask));
        setAllCaps(false);setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        setTextColor(0xFFF7FBFF);setIconTint(ColorStateList.valueOf(0xFFF5FAFF));
        setElevation(3*density);setLetterSpacing(0);
    }
}
