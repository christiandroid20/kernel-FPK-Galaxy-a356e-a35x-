package io.fpk.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Inert compatibility stub. Automatic privileged writes at boot are disabled. */
@Deprecated
public final class Boot extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        // Intentionally no-op: FPK Manager is read-only in this development stage.
    }
}
