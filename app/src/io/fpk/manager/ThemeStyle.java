package io.fpk.manager;
import android.content.Context;import android.graphics.Color;import android.graphics.Typeface;import android.graphics.drawable.GradientDrawable;
final class ThemeStyle{
 float density;String mode;
 ThemeStyle(Context c){density=c.getResources().getDisplayMetrics().density;mode=c.getSharedPreferences("fpk",Context.MODE_PRIVATE).getString("theme","classic");}
 static ThemeStyle from(Context c){return new ThemeStyle(c);}
 boolean girly(){return mode.equals("girly");} boolean oneui(){return mode.equals("oneui");}
 int background(){return girly()?Color.rgb(30,22,42):oneui()?Color.rgb(18,20,25):Color.rgb(20,18,27);}
 int surface(){return girly()?Color.rgb(48,35,56):oneui()?Color.rgb(30,32,40):Color.rgb(31,28,41);}
 int surfaceAlt(){return girly()?Color.rgb(68,48,76):oneui()?Color.rgb(48,51,59):Color.rgb(43,37,55);}
 int hero(){return girly()?Color.rgb(76,42,76):oneui()?Color.rgb(37,47,65):Color.rgb(48,35,57);}
 int text(){return Color.rgb(250,247,252);}
 int secondary(){return oneui()?Color.rgb(183,190,202):girly()?Color.rgb(211,184,216):Color.rgb(190,174,198);}
 int accent(){return girly()?Color.rgb(255,145,202):oneui()?Color.rgb(145,190,255):Color.rgb(244,160,202);}
 int stroke(){return girly()?Color.rgb(112,73,119):oneui()?Color.rgb(70,74,84):Color.rgb(76,65,91);}
 int track(){return girly()?Color.rgb(83,55,91):oneui()?Color.rgb(61,65,75):Color.rgb(64,52,76);}
 int cardRadius(){return oneui()?18:girly()?25:20;}
 int buttonRadius(){return oneui()?14:girly()?22:18;}
 int cardPad(){return girly()?18:oneui()?16:16;}
 Typeface heading(){return girly()?Typeface.create("serif",Typeface.BOLD):oneui()?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.create("sans-serif-condensed",Typeface.BOLD);}
 Typeface body(){return Typeface.create(oneui()?"sans-serif":girly()?"sans-serif-rounded":"sans-serif",Typeface.NORMAL);}
 String mark(){return girly()?"✦":oneui()?"◉":"F";}
 String icon(String key){if(girly()){if(key.contains("CPU"))return "♡";if(key.contains("GRAPH")||key.contains("GPU"))return "✧";if(key.contains("THERM"))return "☼";if(key.contains("BAT"))return "♥";if(key.contains("DEVICE")||key.contains("KERNEL"))return "✿";if(key.contains("LOG"))return "✎";return "✦";}if(oneui()){if(key.contains("CPU"))return "▥";if(key.contains("GRAPH")||key.contains("GPU"))return "▧";if(key.contains("THERM"))return "♨";if(key.contains("BAT"))return "▰";if(key.contains("DEVICE")||key.contains("KERNEL"))return "▣";if(key.contains("LOG"))return "≡";return "●";}if(key.contains("CPU"))return "▤";if(key.contains("GRAPH")||key.contains("GPU"))return "▧";if(key.contains("THERM"))return "◉";if(key.contains("BAT"))return "▰";if(key.contains("DEVICE")||key.contains("KERNEL"))return "▣";if(key.contains("LOG"))return "⌁";return "◆";}
 String tab(String key){String i=icon(key);return i+"  "+key;}
 int dp(int n){return (int)(n*density+0.5f);}
 GradientDrawable rounded(int fill,int outline,int radius){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));g.setStroke(dp(oneui()?1:girly()?1:1),outline);return g;}
 GradientDrawable heroDrawable(){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{hero(),surfaceAlt(),surface()});g.setCornerRadius(dp(cardRadius()+2));g.setStroke(dp(1),stroke());return g;}
}