package io.fpk.manager;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Actions {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fpk", Context.MODE_PRIVATE);
    }

    static synchronized void log(Context c, String msg) {
        String t = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        String all = t + "  " + msg.trim() + "\n" + prefs(c).getString("log", "");
        prefs(c).edit().putString("log", all.substring(0, Math.min(all.length(), 6000))).commit();
    }

    /** Lee, guarda el original una vez y escribe o restaura un ajuste (value null = restaurar). */
    private static String setting(Context c, String table, String key, String value) {
        String orig = prefs(c).getString("orig_" + key, null);
        if (orig == null) {
            if (value == null) return "";
            orig = Core.run(true, "settings get " + table + " " + key).trim();
            if (!orig.matches("null|[0-9]+([.][0-9]+)?")) return key + ": no disponible\n";
            prefs(c).edit().putString("orig_" + key, orig).commit();
        }
        String v = value != null ? value : orig;
        String cmd = v.equals("null") ? "settings delete " + table + " " + key + " >/dev/null"
            : "settings put " + table + " " + key + " " + v;
        return Core.run(true, cmd + " && echo \"" + key + " = " + v + "\"");
    }

    /** hz: -1 original, 0 = 60 Hz, 1 = adaptativo, 2 = mínimo 120 Hz. Experimental en One UI. */
    private static String refresh(Context c, int hz) {
        String mode = hz < 0 ? null : (hz == 0 ? "0" : "1");
        return setting(c, "secure", "refresh_rate_mode", mode)
            + setting(c, "system", "min_refresh_rate", hz == 2 ? "120.0" : null);
    }

    static String apply(Context c, String name, String cpu, int min, int max, int hz) {
        if (!Core.run(true, "id -u").trim().equals("0")) {
            log(c, name + ": sin Root, no se aplicó");
            return "Sin acceso Root: solo lectura.";
        }
        String out = Core.run(true, Core.apply("/sys", cpu, min, max)) + refresh(c, hz);
        prefs(c).edit().putString("name", name).putString("cpu", cpu)
            .putInt("min", min).putInt("max", max).putInt("hz", hz).commit();
        log(c, name + "\n" + out);
        return out;
    }
}
