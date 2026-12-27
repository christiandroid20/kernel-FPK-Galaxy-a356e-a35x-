package io.fpk.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class Boot extends BroadcastReceiver {
    @Override public void onReceive(final Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        final SharedPreferences p = Actions.prefs(c);
        if (!p.getBoolean("boot", false) || !p.contains("name")) return;
        final PendingResult r = goAsync();
        new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(5000);
                    Actions.apply(c, p.getString("name", ""), p.getString("cpu", "balanced"),
                        p.getInt("min", 0), p.getInt("max", 0), p.getInt("hz", -1));
                } catch (InterruptedException ignored) {
                } finally {
                    r.finish();
                }
            }
        }).start();
    }
}
