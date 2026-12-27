package io.fpk.manager;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Preferencias locales y registro. No ejecuta comandos ni solicita privilegios. */
final class Actions {
    private Actions() {}
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fpk", Context.MODE_PRIVATE);
    }
    static synchronized void log(Context c, String msg) {
        String t=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
        String all=t+"  "+msg.trim()+"\n"+prefs(c).getString("log", "");
        if (all.length()>6000) all=all.substring(0,6000);
        prefs(c).edit().putString("log",all).apply();
    }
}
