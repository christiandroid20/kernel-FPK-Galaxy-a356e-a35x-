package io.fpk.manager;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

/** Dos apariencias opcionales; la predeterminada es neutral y no impone identidad personal. */
final class ThemeStyle {
    static final String STANDARD = "standard";
    static final String CHRISTY = "christy";

    private final int background;
    private final int surface;
    private final int primary;
    private final int secondary;
    private final int accent;
    private final int accentText;

    private ThemeStyle(boolean christy) {
        if (christy) {
            background = Color.rgb(23, 28, 51);
            surface = Color.rgb(36, 43, 75);
            primary = Color.rgb(245, 238, 222);
            secondary = Color.rgb(185, 190, 224);
            accent = Color.rgb(211, 62, 151);
            accentText = Color.WHITE;
        } else {
            background = Color.rgb(243, 245, 248);
            surface = Color.WHITE;
            primary = Color.rgb(31, 41, 55);
            secondary = Color.rgb(91, 103, 119);
            accent = Color.rgb(45, 99, 180);
            accentText = Color.WHITE;
        }
    }

    static ThemeStyle from(Context context) {
        String selected = Actions.prefs(context).getString("theme", STANDARD);
        return new ThemeStyle(CHRISTY.equals(selected));
    }

    void applyRoot(View view) {
        view.setBackgroundColor(background);
    }

    void styleText(TextView view, boolean heading) {
        view.setTextColor(heading ? primary : secondary);
        view.setTextSize(heading ? 18 : 14);
        if (heading) view.setPadding(0, 8, 0, 8);
    }

    void styleButton(Button button) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(surface);
        shape.setCornerRadius(dp(button.getContext(), 14));
        shape.setStroke(dp(button.getContext(), 1), accent);
        button.setBackground(shape);
        button.setTextColor(accent == Color.TRANSPARENT ? primary : accent);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setPadding(dp(button.getContext(), 14), dp(button.getContext(), 10),
            dp(button.getContext(), 14), dp(button.getContext(), 10));
    }

    void styleCheckBox(CheckBox checkBox) {
        checkBox.setTextColor(primary);
        checkBox.setTextSize(14);
        checkBox.setPadding(dp(checkBox.getContext(), 8), dp(checkBox.getContext(), 8),
            dp(checkBox.getContext(), 8), dp(checkBox.getContext(), 8));
    }

    int surfaceColor() { return surface; }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
