package io.fpk.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.view.View;
import android.widget.*;

public class Main extends Activity {
    private LinearLayout box, controls;
    private TextView info, status;
    private boolean busy;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad);
        final ThemeStyle theme = ThemeStyle.from(this);
        theme.applyRoot(box);
        status = text("Detectando…");
        theme.styleText(status, true);
        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        box.addView(controls);
        button(box, "Actualizar lecturas", new Runnable() {
            public void run() { refresh(); }
        });
        button(box, "Ver registro", new Runnable() {
            public void run() {
                new AlertDialog.Builder(Main.this).setTitle("Registro")
                    .setMessage(Actions.prefs(Main.this).getString("log", "Vacío")).show();
            }
        });
        button(box, "Apariencia", new Runnable() {
            public void run() { chooseTheme(); }
        });
        info = text("");
        theme.styleText(info, false);
        ScrollView s = new ScrollView(this);
        s.addView(box);
        setContentView(s);
        refresh();
    }

    private TextView text(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextIsSelectable(true);
        box.addView(v);
        return v;
    }

    private void button(LinearLayout parent, String label, final Runnable r) {
        Button v = new Button(this);
        v.setText(label);
        ThemeStyle.from(this).styleButton(v);
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { r.run(); }
        });
        parent.addView(v);
    }

    private void refresh() {
        new Thread(new Runnable() {
            public void run() {
                final boolean root = Core.run(true, "id -u").trim().equals("0");
                final String out = Core.run(root, Core.detect("/sys"));
                runOnUiThread(new Runnable() {
                    public void run() { show(root, out); }
                });
            }
        }).start();
    }

    private void show(boolean root, String out) {
        boolean fpk = out.contains("HAS_FPK=1"), gpu = out.contains("HAS_GPU=1");
        status.setText("Modelo: " + Build.MODEL + "\nRoot: " + (root ? "sí" : "no (solo lectura)")
            + "\nKernel FPK: " + (fpk ? "sí" : "no detectado")
            + "\nÚltimo perfil: " + Actions.prefs(this).getString("name", "ninguno"));

        Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        Display d = getWindowManager().getDefaultDisplay();
        StringBuilder s = new StringBuilder(out.replaceAll("HAS_[A-Z]+=1\n", ""));
        if (bat != null)
            s.append("Batería: ").append(bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)).append(" %, ")
             .append(bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f).append(" °C\n");
        s.append("Pantalla: ").append(Math.round(d.getMode().getRefreshRate())).append(" Hz. Modos:");
        for (Display.Mode m : d.getSupportedModes())
            s.append(' ').append(Math.round(m.getRefreshRate()));
        info.setText(s.toString());

        controls.removeAllViews();
        if (!root || !(fpk || gpu)) return;
        for (final Core.Profile p : Core.PROFILES)
            button(controls, p.name, new Runnable() {
                public void run() { apply(p.name, p.cpu, p.gpuMin, p.gpuMax, p.refresh); }
            });
        button(controls, "Personalizado", new Runnable() { public void run() { custom(); } });
        button(controls, "Restaurar stock", new Runnable() {
            public void run() { apply("Stock restaurado", "balanced", 0, 0, -1); }
        });
        CheckBox c = new CheckBox(this);
        c.setText("Aplicar al arrancar");
        ThemeStyle.from(this).styleCheckBox(c);
        c.setChecked(Actions.prefs(this).getBoolean("boot", false));
        c.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton v, boolean on) {
                Actions.prefs(Main.this).edit().putBoolean("boot", on).commit();
            }
        });
        controls.addView(c);
    }

    private void chooseTheme() {
        final String[] labels = {"Estándar (neutral)", "Christy Retro (opcional)"};
        final String[] values = {ThemeStyle.STANDARD, ThemeStyle.CHRISTY};
        String current = Actions.prefs(this).getString("theme", ThemeStyle.STANDARD);
        int selected = ThemeStyle.CHRISTY.equals(current) ? 1 : 0;
        new AlertDialog.Builder(this).setTitle("Apariencia")
            .setSingleChoiceItems(labels, selected, new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    Actions.prefs(Main.this).edit().putString("theme", values[which]).apply();
                    dialog.dismiss();
                    recreate();
                }
            })
            .setNegativeButton("Cancelar", null)
            .show();
    }

    /** Personalizado: CPU, GPU mínima y máxima, y pantalla. */
    private void custom() {
        final String[] cpus = {"balanced", "interactive", "gaming", "powersave", "performance"};
        final String[] clocks = {"0", "455000", "552000", "650000", "754000", "845000"};
        final String[] screens = {"Sin cambios (original)", "60 Hz", "Adaptativo", "120 Hz mínimo"};
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        final Spinner cpu = spinner(l, "Perfil CPU (kernel FPK)", cpus);
        final Spinner min = spinner(l, "GPU mínima (kHz, 0 = libre)", clocks);
        final Spinner max = spinner(l, "GPU máxima (kHz, 0 = libre)", clocks);
        final Spinner hz = spinner(l, "Pantalla (experimental)", screens);
        new AlertDialog.Builder(this).setTitle("Personalizado").setView(l)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Aplicar", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    int lo = Integer.parseInt(clocks[min.getSelectedItemPosition()]);
                    int hi = Integer.parseInt(clocks[max.getSelectedItemPosition()]);
                    if (hi != 0 && lo > hi) {
                        Toast.makeText(Main.this, "La mínima supera la máxima", Toast.LENGTH_LONG).show();
                        return;
                    }
                    apply("Personalizado", cpus[cpu.getSelectedItemPosition()], lo, hi,
                        hz.getSelectedItemPosition() - 1);
                }
            }).show();
    }

    private Spinner spinner(LinearLayout l, String label, String[] items) {
        TextView t = new TextView(this);
        t.setText(label);
        l.addView(t);
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<String>(this,
            android.R.layout.simple_spinner_dropdown_item, items));
        l.addView(s);
        return s;
    }

    private void apply(final String name, final String cpu, final int min,
                       final int max, final int hz) {
        if (busy) return;
        busy = true;
        new Thread(new Runnable() {
            public void run() {
                final String out = Actions.apply(Main.this, name, cpu, min, max, hz);
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy = false;
                        new AlertDialog.Builder(Main.this).setTitle(name).setMessage(out).show();
                        refresh();
                    }
                });
            }
        }).start();
    }
}
