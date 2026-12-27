package io.fpk.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;
import android.widget.*;

/** FPK Manager: diagnóstico seguro sin root para One UI y ROMs AOSP derivadas. */
public class Main extends Activity {
    private LinearLayout root;
    private TextView summary, details;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        render();
        refresh();
    }
    private void render() {
        final ThemeStyle theme=ThemeStyle.from(this);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(18);
        root.setPadding(pad,pad,pad,pad);
        theme.applyRoot(root);
        TextView brand=makeText("FPK Kernel Manager",25,true,theme);
        root.addView(brand);
        root.addView(makeText("Christy Vela  •  Galaxy A35 5G",13,false,theme));
        summary=makeText("Leyendo dispositivo…",16,true,theme);
        root.addView(summary);
        Button refresh=makeButton("Actualizar diagnóstico",theme);
        refresh.setOnClickListener(v -> refresh());
        root.addView(refresh);
        Button appearance=makeButton("Apariencia",theme);
        appearance.setOnClickListener(v -> chooseTheme());
        root.addView(appearance);
        Button log=makeButton("Registro local",theme);
        log.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Registro FPK")
            .setMessage(Actions.prefs(this).getString("log","Todavía no hay registros."))
            .setPositiveButton("Cerrar",null).show());
        root.addView(log);
        details=makeText("",14,false,theme);
        root.addView(details);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }
    private TextView makeText(String value,int size,boolean heading,ThemeStyle theme) {
        TextView t=new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextIsSelectable(true);
        t.setPadding(0,dp(8),0,dp(8)); theme.styleText(t,heading);
        return t;
    }
    private Button makeButton(String label,ThemeStyle theme) {
        Button b=new Button(this); b.setText(label); theme.styleButton(b); return b;
    }
    private void refresh() {
        summary.setText("Analizando interfaces disponibles…");
        new Thread(() -> {
            Core.Snapshot s=Core.inspect();
            String report=Core.inventory(s);
            runOnUiThread(() -> show(s,report));
        },"fpk-readonly-probe").start();
    }
    private void show(Core.Snapshot s,String report) {
        summary.setText("Dispositivo: "+Build.MODEL
            +"\nFabricante: "+Build.MANUFACTURER
            +"\nROM: "+Build.DISPLAY
            +"\nAndroid: "+Build.VERSION.RELEASE+" (API "+Build.VERSION.SDK_INT+")"
            +"\nKernel FPK: "+(s.fpkPresent?"interfaz detectada":"no detectado")
            +"\nModo: diagnóstico sin root");
        StringBuilder b=new StringBuilder(report);
        Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery!=null) {
            int level=battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
            int temp=battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1);
            b.append("\n\nBatería: ").append(level).append("%");
            if(temp>=0)b.append(" • ").append(temp/10f).append(" °C");
        }
        Display d=getWindowManager().getDefaultDisplay();
        b.append("\nFrecuencia de pantalla: ").append(Math.round(d.getRefreshRate())).append(" Hz");
        details.setText(b.toString());
        Actions.log(this,"Diagnóstico actualizado; FPK="+s.fpkPresent+", GPU="+s.gpuPresent);
    }
    private void chooseTheme() {
        final String[] labels={"Estándar neutral","Christy Retro (opcional)"};
        final String[] values={ThemeStyle.STANDARD,ThemeStyle.CHRISTY};
        String current=Actions.prefs(this).getString("theme",ThemeStyle.STANDARD);
        int selected=ThemeStyle.CHRISTY.equals(current)?1:0;
        new AlertDialog.Builder(this).setTitle("Apariencia")
            .setSingleChoiceItems(labels,selected,(dialog,which)->{
                Actions.prefs(this).edit().putString("theme",values[which]).apply();
                dialog.dismiss(); recreate();
            }).setNegativeButton("Cancelar",null).show();
    }
    private int dp(int value) {
        return (int)(value*getResources().getDisplayMetrics().density+0.5f);
    }
}
