package io.fpk.manager;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

/** Paleta visual compacta para el panel de diagnóstico FPK. */
final class ThemeStyle {
    private final int background = Color.rgb(12, 17, 29);
    private final int surface = Color.rgb(23, 31, 48);
    private final int primary = Color.rgb(239, 244, 252);
    private final int secondary = Color.rgb(151, 164, 185);
    private final int accent = Color.rgb(105, 178, 255);
    private final int stroke = Color.rgb(43, 57, 80);
    private final int badge = Color.rgb(27, 45, 68);
    private final float density;

    private ThemeStyle(Context context) {
        density = context.getResources().getDisplayMetrics().density;
    }

    static ThemeStyle from(Context context) {
        return new ThemeStyle(context);
    }

    int background() { return background; }
    int surface() { return surface; }
    int primary() { return primary; }
    int secondary() { return secondary; }
    int accent() { return accent; }
    int stroke() { return stroke; }
    int badge() { return badge; }

    GradientDrawable rounded(int fill, int outline, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(1), outline);
        return shape;
    }

    private int dp(int value) {
        return (int)(value * density + 0.5f);
    }
}
