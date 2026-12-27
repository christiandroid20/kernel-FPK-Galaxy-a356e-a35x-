package io.fpk.manager;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

final class ThemeStyle {
    private final float density;
    private ThemeStyle(Context context) {
        density = context.getResources().getDisplayMetrics().density;
    }
    static ThemeStyle from(Context context) { return new ThemeStyle(context); }
    int background() { return Color.rgb(35, 31, 45); }
    int surface() { return Color.rgb(53, 46, 64); }
    int surfaceAlt() { return Color.rgb(65, 55, 75); }
    int primary() { return Color.rgb(250, 237, 246); }
    int secondary() { return Color.rgb(195, 177, 198); }
    int accent() { return Color.rgb(244, 166, 204); }
    int accent2() { return Color.rgb(190, 174, 235); }
    int stroke() { return Color.rgb(105, 84, 117); }
    int badge() { return Color.rgb(79, 62, 91); }
    int cream() { return Color.rgb(239, 225, 205); }
    GradientDrawable rounded(int fill, int outline, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(1), outline);
        return shape;
    }
    int dp(int value) { return (int)(value * density + 0.5f); }
}
