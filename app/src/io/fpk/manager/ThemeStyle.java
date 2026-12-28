package io.fpk.manager;
import android.content.Context;import android.graphics.Color;import android.graphics.drawable.GradientDrawable;
final class ThemeStyle{
 float density;String mode;
 ThemeStyle(Context c){density=c.getResources().getDisplayMetrics().density;mode=c.getSharedPreferences("fpk",Context.MODE_PRIVATE).getString("theme","classic");}
 static ThemeStyle from(Context c){return new ThemeStyle(c);}
 int background(){return mode.equals("girly")?Color.rgb(30,22,42):mode.equals("oneui")?Color.rgb(18,20,25):Color.rgb(20,18,27);}
 int surface(){return mode.equals("girly")?Color.rgb(48,35,56):mode.equals("oneui")?Color.rgb(30,32,40):Color.rgb(31,28,41);}
 int surfaceAlt(){return mode.equals("girly")?Color.rgb(68,48,76):mode.equals("oneui")?Color.rgb(48,51,59):Color.rgb(43,37,55);}
 int hero(){return mode.equals("girly")?Color.rgb(76,42,76):mode.equals("oneui")?Color.rgb(37,47,65):Color.rgb(48,35,57);}
 int text(){return Color.rgb(250,247,252);}
 int secondary(){return mode.equals("oneui")?Color.rgb(183,190,202):Color.rgb(190,174,198);}
 int accent(){return mode.equals("girly")?Color.rgb(255,145,202):mode.equals("oneui")?Color.rgb(145,190,255):Color.rgb(244,160,202);}
 int stroke(){return mode.equals("girly")?Color.rgb(112,73,119):mode.equals("oneui")?Color.rgb(70,74,84):Color.rgb(76,65,91);}
 int track(){return mode.equals("girly")?Color.rgb(83,55,91):mode.equals("oneui")?Color.rgb(61,65,75):Color.rgb(64,52,76);}
 int dp(int n){return (int)(n*density+0.5f);}
 GradientDrawable rounded(int fill,int outline,int radius){GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));g.setStroke(dp(1),outline);return g;}
}