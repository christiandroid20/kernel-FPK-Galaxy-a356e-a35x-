package io.fpk.manager;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.system.Os;
import android.system.StructUtsname;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** FPK Manager: live read-only manager shell for Samsung Galaxy A35. */
public class Main extends Activity {
    private ThemeStyle theme;
    private LinearLayout page, nav;
    private TextView cpuValue, cpuFreq, gpuValue, gpuFreq, tempValue, batteryValue;
    private TextView deviceValue, kernelValue, fpkValue, gpuStatus, updatedValue;
    private ProgressBar cpuBar, batteryBar;
    private String currentPage="HOME";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean updating=false;
    private final Runnable ticker=new Runnable() {
        @Override public void run() { refresh(); handler.postDelayed(this,2000); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        theme=ThemeStyle.from(this);
        getWindow().setStatusBarColor(theme.background());
        getWindow().setNavigationBarColor(theme.background());
        buildShell();
        showPage("HOME");
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(ticker); handler.post(ticker); }
    @Override protected void onPause() { handler.removeCallbacks(ticker); super.onPause(); }

    private int dp(int v){ return theme.dp(v); }
    private void buildShell() {
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.background());
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18),dp(14),dp(18),dp(12));
        TextView logo=label("♡",25,true,theme.accent());
        logo.setGravity(Gravity.CENTER);
        logo.setBackground(theme.rounded(theme.surfaceAlt(),theme.stroke(),16));
        header.addView(logo,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout brand=new LinearLayout(this); brand.setOrientation(LinearLayout.VERTICAL);
        brand.setPadding(dp(12),0,0,0);
        brand.addView(label("FPK  /  SYSTEM TOOL",10,true,theme.accent()));
        brand.addView(label("Kernel Manager",21,true,theme.primary()));
        header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label("BETA 0.5",10,true,theme.secondary());
        header.addView(version);
        root.addView(header);

        HorizontalScrollView hs=new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        nav=new LinearLayout(this); nav.setPadding(dp(12),dp(3),dp(12),dp(12));
        nav.setOrientation(LinearLayout.HORIZONTAL); hs.addView(nav);
        String[] pages={"HOME","CPU","GPU","PROFILES","KERNEL","MONITOR"};
        for(String p:pages){
            Button b=navButton(p);
            b.setOnClickListener(v->showPage(p));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(40));
            lp.setMargins(dp(4),0,dp(4),0); nav.addView(b,lp);
        }
        root.addView(hs);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        page=new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18),dp(4),dp(18),dp(28));
        scroll.addView(page); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView footer=label("✦  CHRISTY EDITION  ·  RETRO SYSTEMS  ✦",9,true,theme.secondary());
        footer.setGravity(Gravity.CENTER); footer.setPadding(0,dp(8),0,dp(10));
        root.addView(footer);
        setContentView(root);
    }

    private Button navButton(String s){
        Button b=new Button(this); b.setText(s); b.setAllCaps(false); b.setTextSize(10);
        b.setTextColor(theme.primary()); b.setPadding(dp(10),0,dp(10),0);
        b.setBackground(theme.rounded(theme.surface(),theme.stroke(),18)); return b;
    }
    private TextView label(String s,int size,boolean bold,int color){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);
        t.setIncludeFontPadding(true); return t;
    }
    private LinearLayout card(){
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(15),dp(14),dp(15),dp(14));
        c.setBackground(theme.rounded(theme.surface(),theme.stroke(),18)); return c;
    }
    private void gap(int h){ View v=new View(this); page.addView(v,new LinearLayout.LayoutParams(1,dp(h))); }
    private void section(String title,String sub){
        page.addView(label(title,21,true,theme.primary()));
        if(sub!=null) page.addView(label(sub,12,false,theme.secondary()));
        gap(12);
    }
    private void addCard(LinearLayout c){ page.addView(c,new LinearLayout.LayoutParams(-1,-2)); gap(10); }
    private ProgressBar meter(LinearLayout parent,String title){
        parent.addView(label(title,12,true,theme.secondary()));
        ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        p.setMax(100); p.setProgressTintList(android.content.res.ColorStateList.valueOf(theme.accent()));
        p.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(theme.badge()));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(9)); lp.topMargin=dp(8); lp.bottomMargin=dp(10);
        parent.addView(p,lp); return p;
    }
    private void showPage(String name){
        currentPage=name; page.removeAllViews();
        if("HOME".equals(name)) renderHome();
        else if("CPU".equals(name)) renderCpu();
        else if("GPU".equals(name)) renderGpu();
        else if("PROFILES".equals(name)) renderProfiles();
        else if("KERNEL".equals(name)) renderKernel();
        else renderMonitor();
        refresh();
    }
    private void renderHome(){
        page.addView(label("GOOD EVENING, CHRISTY  ♡",11,true,theme.accent()));
        page.addView(label("System overview",25,true,theme.primary()));
        page.addView(label("Live hardware telemetry · Galaxy A35",12,false,theme.secondary())); gap(16);
        LinearLayout c=card();
        c.addView(label("CPU LOAD",10,true,theme.accent()));
        cpuValue=label("— %",32,true,theme.primary()); c.addView(cpuValue);
        cpuBar=meter(c,"Uso total del procesador");
        cpuFreq=label("Frecuencia: —",12,false,theme.secondary()); c.addView(cpuFreq);
        addCard(c);
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout a=card(),b=card();
        a.addView(label("GPU",10,true,theme.accent2())); gpuValue=label("—",23,true,theme.primary()); a.addView(gpuValue);
        gpuFreq=label("Frecuencia —",11,false,theme.secondary()); a.addView(gpuFreq);
        b.addView(label("TEMPERATURA",10,true,theme.accent())); tempValue=label("— °C",23,true,theme.primary()); b.addView(tempValue);
        row.addView(a,new LinearLayout.LayoutParams(0,-2,1)); LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1); bp.leftMargin=dp(9); row.addView(b,bp); page.addView(row); gap(10);
        LinearLayout bat=card(); bat.addView(label("BATTERY",10,true,theme.accent2()));
        batteryValue=label("—",22,true,theme.primary()); bat.addView(batteryValue); batteryBar=meter(bat,"Nivel de batería"); addCard(bat);
        LinearLayout device=card(); device.addView(label("DEVICE / KERNEL",10,true,theme.accent()));
        deviceValue=label("Detectando…",14,true,theme.primary()); device.addView(deviceValue);
        kernelValue=label("Kernel: —",12,false,theme.secondary()); device.addView(kernelValue); addCard(device);
        updatedValue=label("Actualizando cada 2 segundos",10,false,theme.secondary()); updatedValue.setGravity(Gravity.CENTER); page.addView(updatedValue);
    }
    private void renderCpu(){
        section("CPU  ♡","Procesador · lecturas del sistema en vivo");
        LinearLayout c=card(); c.addView(label("USO TOTAL",10,true,theme.accent()));
        cpuValue=label("— %",34,true,theme.primary()); c.addView(cpuValue); cpuBar=meter(c,"Carga agregada");
        cpuFreq=label("Frecuencia media: —",13,false,theme.secondary()); c.addView(cpuFreq);
        c.addView(label("Núcleos detectados: —",12,false,theme.secondary())); addCard(c);
        LinearLayout info=card(); info.addView(label("LECTURA SEGURA",12,true,theme.accent2()));
        info.addView(label("Los valores se leen de /proc y sysfs cuando Android permite acceso. No se cambia voltaje, frecuencia ni límites térmicos.",13,false,theme.primary())); addCard(info);
    }
    private void renderGpu(){
        section("GPU  ✦","Estado del procesador gráfico");
        LinearLayout c=card(); c.addView(label("GPU TELEMETRY",10,true,theme.accent2()));
        gpuValue=label("Buscando interfaz…",22,true,theme.primary()); c.addView(gpuValue);
        gpuFreq=label("Frecuencia: —",13,false,theme.secondary()); c.addView(gpuFreq); addCard(c);
        LinearLayout info=card(); gpuStatus=label("La disponibilidad depende del driver Mali y los permisos de lectura del firmware.",13,false,theme.primary()); info.addView(gpuStatus); addCard(info);
    }
    private void renderProfiles(){
        section("Profiles  ♡","Perfiles oficiales de ChristyKernel FPK v1");
        LinearLayout c=card();
        c.addView(label("ESTADO EN VIVO",10,true,theme.accent2()));
        fpkValue=label("Interfaz FPK: buscando…",15,true,theme.primary()); c.addView(fpkValue); gap(8);
        c.addView(label("GALAXY S MODE",12,true,theme.accent()));
        c.addView(label("Permite llegar al OPP superior ya existente en la tabla de CPU. No añade overclock ni elimina límites térmicos.",12,false,theme.secondary())); gap(8);
        c.addView(label("GAMING MODE",12,true,theme.accent()));
        c.addView(label("CPU hasta el OPP superior. La GPU y la optimización de juegos siguen bajo el Game Booster original de Samsung.",12,false,theme.secondary())); gap(8);
        c.addView(label("BALANCED MODE",12,true,theme.accent()));
        c.addView(label("Perfil predeterminado y neutral: respeta schedutil, EMS y las políticas de energía y temperatura de Samsung.",12,false,theme.secondary())); gap(8);
        c.addView(label("INTERACTIVE MODE",12,true,theme.accent()));
        c.addView(label("Delega el impulso táctil al controlador input booster de Samsung; FPK no mantiene frecuencias mínimas artificiales.",12,false,theme.secondary())); gap(8);
        c.addView(label("POWERSAVE MODE",12,true,theme.accent()));
        c.addView(label("Limita la CPU al OPP válido inmediatamente inferior al máximo cuando la política expone más de un OPP.",12,false,theme.secondary())); gap(8);
        c.addView(label("UNDERVOLT MODE",12,true,theme.accent()));
        c.addView(label("No compatible en v1: no hay una interfaz de control de voltaje segura y validada. No se simula su aplicación.",12,false,theme.secondary())); gap(10);
        c.addView(label("SOLO LECTURA",11,true,theme.accent()));
        c.addView(label("El Manager muestra el estado y las capacidades publicadas por el kernel. No aplica perfiles ni escribe en sysfs; el backend privilegiado queda fuera de v1.",12,false,theme.secondary()));
        addCard(c);
        LinearLayout nativeStack=card();
        nativeStack.addView(label("SAMSUNG NATIVE STACK",10,true,theme.accent2()));
        nativeStack.addView(label("Game Booster original: conservado. Driver Mali original: conservado para FPK v1. Mejoras Vulkan/OpenGL: evaluación separada para FPK v2. Audio, controles térmicos y respuesta táctil permanecen en las implementaciones Samsung.",12,false,theme.secondary()));
        addCard(nativeStack);
    }
    private void renderKernel(){
        section("Kernel lab","Información del sistema · diagnóstico");
        LinearLayout c=card(); c.addView(label("DEVICE",10,true,theme.accent()));
        deviceValue=label("—",15,true,theme.primary()); c.addView(deviceValue);
        kernelValue=label("Kernel: —",13,false,theme.secondary()); c.addView(kernelValue); addCard(c);
        LinearLayout k=card(); k.addView(label("FPK INTERFACES",10,true,theme.accent2()));
        fpkValue=label("CPU: —",13,true,theme.primary()); k.addView(fpkValue);
        gpuStatus=label("GPU: —",13,false,theme.secondary()); k.addView(gpuStatus); addCard(k);
        Button log=navButton("Abrir registro local"); log.setOnClickListener(v->showLog()); page.addView(log);
    }
    private void renderMonitor(){
        section("Monitor  ✦","Actualización automática cada 2 segundos");
        LinearLayout c=card(); c.addView(label("CPU LOAD",10,true,theme.accent()));
        cpuValue=label("— %",32,true,theme.primary()); c.addView(cpuValue); cpuBar=meter(c,"Uso de CPU"); addCard(c);
        LinearLayout t=card(); t.addView(label("THERMAL",10,true,theme.accent2()));
        tempValue=label("—",23,true,theme.primary()); t.addView(tempValue); addCard(t);
        LinearLayout b=card(); b.addView(label("BATTERY",10,true,theme.accent()));
        batteryValue=label("—",23,true,theme.primary()); b.addView(batteryValue); batteryBar=meter(b,"Nivel de batería"); addCard(b);
        updatedValue=label("Esperando primera lectura…",11,false,theme.secondary()); page.addView(updatedValue);
    }
    private void refresh(){
        if(updating || page==null)return; updating=true;
        new Thread(()->{
            String unameRelease=null, unameVersion=null;
            try {
                StructUtsname uts=Os.uname();
                unameRelease=uts.release;
                unameVersion=uts.version;
            } catch (Exception ignored) {}
            Core.Snapshot s=Core.inspect(unameRelease,unameVersion);
            Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int level=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
            int scale=battery==null?100:battery.getIntExtra(BatteryManager.EXTRA_SCALE,100);
            int temp=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,-1);
            int pct=level<0||scale<=0?-1:(level*100/scale);
            runOnUiThread(()->{
                updating=false;
                String cpu=s.cpuUsage<0?"No disponible":s.cpuUsage+" %";
                if(cpuValue!=null)cpuValue.setText(cpu);
                if(cpuBar!=null)cpuBar.setProgress(Math.max(0,s.cpuUsage));
                if(cpuFreq!=null)cpuFreq.setText("Frecuencia: "+s.cpuFrequency+"  ·  "+s.cpuCores+" núcleos");
                if(gpuValue!=null)gpuValue.setText(s.gpuPresent?"Detectada":"No disponible");
                if(gpuFreq!=null)gpuFreq.setText(s.gpuInfo);
                if(tempValue!=null)tempValue.setText(s.temperature);
                if(batteryValue!=null)batteryValue.setText(pct<0?"No disponible":pct+" %"+(temp<0?"":"  ·  "+String.format(Locale.US,"%.1f °C",temp/10f)));
                if(batteryBar!=null)batteryBar.setProgress(Math.max(0,pct));
                String dev=Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT;
                if(deviceValue!=null)deviceValue.setText(dev);
                if(kernelValue!=null)kernelValue.setText("Linux "+s.kernel);
                if(fpkValue!=null)fpkValue.setText((s.fpkPresent?"ChristyKernel detectado":"FPK no detectado")+"\nInterfaz CPU: "+(s.fpkCpuAvailable?"disponible":"no disponible")+"\nPerfil: "+s.cpuProfile+"\nCapacidades: "+s.cpuCapabilities);
                if(gpuStatus!=null)gpuStatus.setText("GPU: "+(s.gpuPresent?"interfaz de lectura detectada":"interfaz no disponible"));
                if(updatedValue!=null)updatedValue.setText("Última lectura: "+new java.text.SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new java.util.Date()));
                Actions.log(Main.this,"Telemetry refresh · CPU="+cpu+" · GPU="+s.gpuPresent);
            });
        },"fpk-telemetry").start();
    }
    private void showLog(){
        String value=Actions.prefs(this).getString("log","Todavía no hay registros.");
        new AlertDialog.Builder(this).setTitle("FPK · Local log").setMessage(value)
            .setPositiveButton("Cerrar",null).show();
    }
}
