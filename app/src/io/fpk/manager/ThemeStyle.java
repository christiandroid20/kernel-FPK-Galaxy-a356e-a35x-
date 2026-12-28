package io.fpk.manager;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;

final class ThemeStyle {
    final float density;
    final String mode;
    final boolean light;

    ThemeStyle(Context c) {
        density = c.getResources().getDisplayMetrics().density;
        mode = c.getSharedPreferences("fpk", Context.MODE_PRIVATE).getString("theme", "classic");
        String appearance = c.getSharedPreferences("fpk", Context.MODE_PRIVATE).getString("appearance", "auto");
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        light = "light".equals(appearance) || ("auto".equals(appearance) && night != Configuration.UI_MODE_NIGHT_YES);
    }
    static ThemeStyle from(Context c) { return new ThemeStyle(c); }
    boolean girly() { return "girly".equals(mode); }
    boolean oneui() { return "oneui".equals(mode); }
    int background() {
        if (light) return girly()?Color.rgb(255,241,249):oneui()?Color.rgb(246,247,250):Color.rgb(246,239,248);
        return girly()?Color.rgb(30,22,42):oneui()?Color.rgb(18,20,25):Color.rgb(20,18,27);
    }
    int surface() {
        if (light) return girly()?Color.rgb(255,250,253):oneui()?Color.WHITE:Color.rgb(255,249,255);
        return girly()?Color.rgb(48,35,56):oneui()?Color.rgb(30,32,40):Color.rgb(31,28,41);
    }
    int surfaceAlt() {
        if (light) return girly()?Color.rgb(255,225,241):oneui()?Color.rgb(235,238,244):Color.rgb(239,224,243);
        return girly()?Color.rgb(68,48,76):oneui()?Color.rgb(48,51,59):Color.rgb(43,37,55);
    }
    int hero() {
        if (light) return girly()?Color.rgb(255,220,239):oneui()?Color.rgb(225,235,250):Color.rgb(235,211,240);
        return girly()?Color.rgb(76,42,76):oneui()?Color.rgb(37,47,65):Color.rgb(48,35,57);
    }
    int text() { return light?Color.rgb(35,27,42):Color.rgb(250,247,252); }
    int secondary() {
        if (light) return oneui()?Color.rgb(91,101,117):girly()?Color.rgb(127,83,115):Color.rgb(105,81,116);
        return oneui()?Color.rgb(183,190,202):girly()?Color.rgb(211,184,216):Color.rgb(190,174,198);
    }
    int accent() { return girly()?Color.rgb(255, light?105:145, light?184:202):oneui()?Color.rgb(light?54:145,light?112:190,light?205:255):Color.rgb(light?166:244,light?92:160,light?190:202); }
    int stroke() {
        if (light) return girly()?Color.rgb(235,174,211):oneui()?Color.rgb(218,223,232):Color.rgb(219,193,225);
        return girly()?Color.rgb(112,73,119):oneui()?Color.rgb(70,74,84):Color.rgb(76,65,91);
    }
    int track() { return light?Color.rgb(225,218,230):girly()?Color.rgb(83,55,91):oneui()?Color.rgb(61,65,75):Color.rgb(64,52,76); }
    int cardRadius() { return oneui()?18:girly()?25:20; }
    int buttonRadius() { return oneui()?14:girly()?22:18; }
    int cardPad() { return girly()?18:16; }
    Typeface heading() { return girly()?Typeface.create("sans-serif-rounded",Typeface.BOLD):oneui()?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.create("sans-serif-condensed",Typeface.BOLD); }
    Typeface body() { return Typeface.create("sans-serif",Typeface.NORMAL); }
    String mark() { return girly()?"✦":oneui()?"◉":"F"; }
    String icon(String key) {
        if (oneui()) {
            if(key.contains("CPU"))return "●"; if(key.contains("GRAPH")||key.contains("GPU"))return "◉";
            if(key.contains("THERM"))return "●"; if(key.contains("BAT"))return "●";
            if(key.contains("DEVICE")||key.contains("KERNEL"))return "◉"; if(key.contains("LOG"))return "●"; return "●";
        }
        if (girly()) {
            if(key.contains("CPU"))return "♡"; if(key.contains("GRAPH")||key.contains("GPU"))return "✧";
            if(key.contains("THERM"))return "☼"; if(key.contains("BAT"))return "♥";
            if(key.contains("DEVICE")||key.contains("KERNEL"))return "✿"; if(key.contains("LOG"))return "✎"; return "✦";
        }
        if(key.contains("CPU"))return "▤"; if(key.contains("GRAPH")||key.contains("GPU"))return "▧";
        if(key.contains("THERM"))return "◉"; if(key.contains("BAT"))return "▰";
        if(key.contains("DEVICE")||key.contains("KERNEL"))return "▣"; if(key.contains("LOG"))return "⌁"; return "◆";
    }
    String drawableName(String key) { if(key.equals("theme")||key.equals("appearance")||key.equals("fullscreen"))return "fpk_"+key; String family=oneui()?"oneui":girly()?"girly":"classic_plum"; return "fpk_"+family+"_"+key.toLowerCase(java.util.Locale.ROOT); }
    String tab(String key) { return key; }
    int dp(int n) { return (int)(n*density+0.5f); }
    GradientDrawable rounded(int fill,int outline,int radius) {
        GradientDrawable g=new GradientDrawable(); g.setColor(fill); g.setCornerRadius(dp(radius)); g.setStroke(dp(1),outline); return g;
    }
    GradientDrawable heroDrawable() {
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{hero(),surfaceAlt(),surface()});
        g.setCornerRadius(dp(cardRadius()+2)); g.setStroke(dp(1),stroke()); return g;
    }
}
