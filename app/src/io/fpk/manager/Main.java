package io.fpk.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** FPK Manager: panel de diagnóstico seguro y exclusivamente de lectura. */
public class Main extends Activity {
    private ThemeStyle theme;
    private LinearLayout content;
    private TextView deviceValue, kernelValue, cpuValue, gpuValue, batteryValue, updatedValue;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme = ThemeStyle.from(this);
        getWindow().setStatusBarColor(theme.background());
        getWindow().setNavigationBarColor(theme.background());
        render();
        refresh();
    }

    private void render() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(theme.background());

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(28));
        scroll.addView(content);

        // Identidad provisional: el espacio del logo queda deliberadamente sustituible.
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView mark = text("FPK", 17, true, theme.accent());
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(theme.rounded(theme.surface(), theme.accent(), 16));
        LinearLayout.LayoutParams markParams = new LinearLayout.LayoutParams(dp(54), dp(54));
        header.addView(mark, markParams);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        titles.addView(text("KERNEL MANAGER", 11, true, theme.secondary()));
        titles.addView(text("Control center", 23, true, theme.primary()));
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(header);
        space(content, 22);

        TextView eyebrow = text("SAMSUNG  •  GALAXY A35 5G", 11, true, theme.accent());
        content.addView(eyebrow);
        space(content, 7);
        content.addView(text("Estado del dispositivo", 21, true, theme.primary()));
        content.addView(text("Resumen local de hardware y kernel", 13, false, theme.secondary()));
        space(content, 16);

        LinearLayout statusCard = card();
        statusCard.addView(text("DISPOSITIVO", 10, true, theme.secondary()));
        deviceValue = text("Detectando modelo…", 17, true, theme.primary());
        statusCard.addView(deviceValue);
        space(statusCard, 10);
        statusCard.addView(text("KERNEL EN EJECUCIÓN", 10, true, theme.secondary()));
        kernelValue = text("Consultando versión…", 14, true, theme.primary());
        statusCard.addView(kernelValue);
        space(statusCard, 10);
        batteryValue = text("Batería: —", 13, false, theme.secondary());
        statusCard.addView(batteryValue);
        content.addView(statusCard);
        space(content, 18);

        content.addView(text("Interfaces del sistema", 18, true, theme.primary()));
        content.addView(text("Detección de nodos disponibles; no se realizan cambios.", 12, false, theme.secondary()));
        space(content, 10);

        LinearLayout cpuCard = card();
        cpuCard.addView(rowLabel("CPU / FPK", "LECTURA"));
        cpuValue = text("Esperando diagnóstico…", 14, false, theme.primary());
        cpuCard.addView(cpuValue);
        content.addView(cpuCard);
        space(content, 9);

        LinearLayout gpuCard = card();
        gpuCard.addView(rowLabel("GPU", "LECTURA"));
        gpuValue = text("Esperando diagnóstico…", 14, false, theme.primary());
        gpuCard.addView(gpuValue);
        content.addView(gpuCard);
        space(content, 18);

        content.addView(text("Herramientas", 18, true, theme.primary()));
        space(content, 9);
        Button refresh = button("Actualizar diagnóstico");
        refresh.setOnClickListener(v -> refresh());
        content.addView(refresh);
        space(content, 8);
        Button log = button("Ver registro local");
        log.setOnClickListener(v -> showLog());
        content.addView(log);
        space(content, 18);

        LinearLayout note = card();
        note.addView(text("MODO DE DESARROLLO", 10, true, theme.accent()));
        note.addView(text("Solo lectura · Sin root · Sin escrituras en sysfs · Sin cambios al arranque",
            13, true, theme.primary()));
        space(note, 8);
        note.addView(text("Los controles de ajuste permanecerán ocultos hasta que el kernel y sus interfaces estén implementados y validados.", 12, false, theme.secondary()));
        content.addView(note);
        space(content, 12);

        updatedValue = text("Última lectura: pendiente", 11, false, theme.secondary());
        updatedValue.setGravity(Gravity.CENTER);
        content.addView(updatedValue);
        content.addView(text("FPK Manager  •  versión experimental", 11, false, theme.secondary()));
        ((TextView)content.getChildAt(content.getChildCount()-1)).setGravity(Gravity.CENTER);
        setContentView(scroll);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(15), dp(16), dp(15));
        box.setBackground(theme.rounded(theme.surface(), theme.stroke(), 18));
        return box;
    }

    private LinearLayout rowLabel(String label, String tag) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(label, 15, true, theme.primary()),
            new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = text(tag, 10, true, theme.accent());
        badge.setPadding(dp(9), dp(5), dp(9), dp(5));
        badge.setBackground(theme.rounded(theme.badge(), theme.stroke(), 20));
        row.addView(badge);
        return row;
    }

    private TextView text(String value, int size, boolean bold, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setIncludeFontPadding(true);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setTextSize(14);
        view.setTextColor(theme.accent());
        view.setBackground(theme.rounded(theme.surface(), theme.stroke(), 14));
        view.setPadding(dp(12), dp(7), dp(12), dp(7));
        return view;
    }

    private void space(LinearLayout parent, int heightDp) {
        View spacer = new View(this);
        parent.addView(spacer, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    private void refresh() {
        if (deviceValue == null) return;
        deviceValue.setText("Leyendo información del dispositivo…");
        new Thread(() -> {
            Core.Snapshot snapshot = Core.inspect();
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int temp = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            String batteryText = level < 0 ? "Batería: no disponible" : "Batería: " + level + "%"
                + (temp < 0 ? "" : "  •  " + (temp / 10f) + " °C");
            runOnUiThread(() -> {
                deviceValue.setText(Build.MANUFACTURER + " " + Build.MODEL
                    + "\nAndroid " + Build.VERSION.RELEASE + "  •  API " + Build.VERSION.SDK_INT);
                kernelValue.setText("Linux " + snapshot.kernel);
                cpuValue.setText(snapshot.fpkPresent
                    ? "Interfaz FPK detectada\nPerfil: " + snapshot.cpuProfile
                        + "\nCapacidades: " + snapshot.cpuCapabilities
                    : "Interfaz FPK no detectada\nEl panel no aplica perfiles ni modifica frecuencias.");
                gpuValue.setText(snapshot.gpuPresent
                    ? "Nodo de información GPU detectado\n" + snapshot.gpuInfo
                    : "Nodo de información GPU no detectado");
                batteryValue.setText(batteryText);
                updatedValue.setText("Lectura actualizada");
                Actions.log(this, "Diagnóstico actualizado; FPK=" + snapshot.fpkPresent
                    + ", GPU=" + snapshot.gpuPresent);
            });
        }, "fpk-read-only-diagnostic").start();
    }

    private void showLog() {
        String value = Actions.prefs(this).getString("log", "Todavía no hay registros.");
        new AlertDialog.Builder(this).setTitle("Registro local")
            .setMessage(value).setPositiveButton("Cerrar", null).show();
    }

    private int dp(int value) {
        return (int)(value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
