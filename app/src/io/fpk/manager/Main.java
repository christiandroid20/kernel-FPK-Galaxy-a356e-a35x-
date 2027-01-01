package io.fpk.manager;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class Main extends Activity {
    private ThemeStyle t; private LinearLayout body,nav;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Core.Snapshot snapshot; private String selected="OVERVIEW";
    private boolean busy,ready,immersive;
    private String lastProfileUiKey="";
    private TextView cpuValue,cpuMeta,gpuValue,gpuMeta,tempValue,batteryValue,deviceValue,kernelValue,fpkValue,profileValue,stamp,rootValue,logValue,activeModeValue,activeModeMeta,activeModeChip;
    private ProgressBar cpuBar,batteryBar;
    private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,2500);}};
    private int d(int n){return t.dp(n);}
    private LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(1);return x;}
    private TextView label(String s,int z,int c,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(z);v.setTextColor(c);v.setTypeface(bold?t.heading():t.body());v.setLetterSpacing(t.girly()?0.015f:t.oneui()?0f:0.018f);return v;}
    private LinearLayout card(){LinearLayout x=col();x.setPadding(d(t.cardPad()),d(t.cardPad()-1),d(t.cardPad()),d(t.cardPad()-1));x.setBackground(t.rounded(t.surface(),t.stroke(),t.cardRadius()));return x;}
    private void add(LinearLayout p,View v){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,-2);q.bottomMargin=d(11);p.addView(v,q);}
    private void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,d(n)));}
    private ImageView iconView(String key,int size){
        ImageView v=new ImageView(this);int id=getResources().getIdentifier(t.drawableName(key),"drawable",getPackageName());
        if(id!=0)v.setImageResource(id);if(key.equals("theme")||key.equals("appearance")||key.equals("fullscreen"))v.setImageTintList(android.content.res.ColorStateList.valueOf(t.accent()));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setContentDescription(key);v.setLayoutParams(new LinearLayout.LayoutParams(d(size),d(size)));return v;
    }
    private String iconKey(String s){if(s.contains("CPU"))return "cpu";if(s.contains("GRAPH")||s.contains("GPU"))return "gpu";if(s.contains("THERM"))return "temperature";if(s.contains("BAT"))return "battery";if(s.contains("DEVICE")||s.contains("KERNEL"))return "kernel";if(s.contains("LOG"))return "log";return "overview";}
    private void cap(LinearLayout p,String s){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(iconView(iconKey(s),18));
        TextView text=label(s.toUpperCase(Locale.ROOT),10,t.accent(),true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=d(8);row.addView(text,lp);p.addView(row);
    }
    private void title(String a,String b,String c){body.addView(label(t.icon(a)+"   "+a.toUpperCase(Locale.ROOT),10,t.accent(),true));gap(body,5);body.addView(label(b,t.girly()?28:t.oneui()?25:27,t.text(),true));gap(body,4);body.addView(label(c,12,t.secondary(),false));gap(body,16);}
    private void info(String a,String b){LinearLayout c=card();cap(c,a);gap(c,7);c.addView(label(b,12,t.secondary(),false));add(body,c);}
    private ProgressBar meter(LinearLayout p){ProgressBar b=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);b.setMax(100);b.setProgressTintList(android.content.res.ColorStateList.valueOf(t.accent()));b.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(t.track()));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,d(8));q.topMargin=d(10);p.addView(b,q);return b;}
    private Button button(String text,boolean primary){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(12);b.setTypeface(t.heading());b.setMinHeight(d(42));b.setTextColor(primary?t.background():t.text());b.setBackground(t.rounded(primary?t.accent():t.surfaceAlt(),t.stroke(),t.buttonRadius()));return b;}
    @Override public void onCreate(Bundle state){super.onCreate(state);try{t=ThemeStyle.from(this);immersive=Actions.prefs(this).getBoolean("immersive",false);buildShell();showPage("OVERVIEW");ready=true;}catch(Throwable e){android.util.Log.e("FPK-Manager","Startup failure",e);showFatal(e);}}
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(tick);if(ready)handler.post(tick);}
    @Override protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
    private void buildShell(){
        LinearLayout root=col();root.setBackgroundColor(t.background());
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(d(19),d(16),d(19),d(12));
        TextView mark=label(t.mark(),23,t.background(),true);mark.setGravity(Gravity.CENTER);mark.setBackground(t.rounded(t.accent(),t.accent(),t.oneui()?14:t.girly()?23:15));head.addView(mark,new LinearLayout.LayoutParams(d(46),d(46)));
        LinearLayout brand=col();brand.setPadding(d(12),0,0,0);brand.addView(label("F P K  /  A 3 5",10,t.accent(),true));brand.addView(label("Kernel Manager",20,t.text(),true));head.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView ver=label("0.6.6 DEV",10,t.secondary(),true);ver.setPadding(d(10),d(7),d(10),d(7));ver.setBackground(t.rounded(t.surfaceAlt(),t.stroke(),20));head.addView(ver);root.addView(head);
        HorizontalScrollView tabs=new HorizontalScrollView(this);tabs.setHorizontalScrollBarEnabled(false);nav=new LinearLayout(this);nav.setPadding(d(12),d(5),d(12),d(12));
        String[] pages={"OVERVIEW","CPU","GPU","PROFILES","KERNEL","LOG"};
        for(String page:pages){final String key=page;String caption=page.equals("OVERVIEW")?"Inicio":page.equals("PROFILES")?"Perfiles":page.equals("KERNEL")?"Kernel":page.equals("LOG")?"Registro":page;
            Button b=button(caption,false);b.setTag(key);b.setTextSize(10);b.setMinWidth(d(76));
            String iconKey=key.equals("OVERVIEW")?"overview":key.toLowerCase(Locale.ROOT);int iconId=getResources().getIdentifier(t.drawableName(iconKey),"drawable",getPackageName());
            if(iconId!=0){android.graphics.drawable.Drawable dr=getDrawable(iconId);dr.setBounds(0,0,d(15),d(15));b.setCompoundDrawables(dr,null,null,null);b.setCompoundDrawablePadding(d(4));}LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-2,d(40));q.setMargins(d(3),0,d(3),0);nav.addView(b,q);b.setOnClickListener(v->showPage(key));}
        tabs.addView(nav);root.addView(tabs);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=col();body.setPadding(d(18),d(8),d(18),d(26));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView foot=label("CHRISTY VELA  ·  FPK KERNEL CONTROL",9,t.secondary(),true);foot.setGravity(Gravity.CENTER);foot.setPadding(0,d(9),0,d(12));root.addView(foot);setContentView(root);styleNav();root.post(this::applyImmersive);
    }
    private void styleNav(){if(nav==null)return;for(int i=0;i<nav.getChildCount();i++){Button b=(Button)nav.getChildAt(i);boolean a=String.valueOf(b.getTag()).equals(selected);b.setTextColor(a?t.background():t.text());b.setBackground(t.rounded(a?t.accent():t.surface(),t.stroke(),t.buttonRadius()));}}
    private void applyImmersive(){View v=getWindow().getDecorView();if(Build.VERSION.SDK_INT>=30){WindowInsetsController c=v.getWindowInsetsController();if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);if(immersive)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());}}else{v.setSystemUiVisibility(immersive?(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}}
    private void showPage(String p){selected=p;body.removeAllViews();styleNav();cpuValue=cpuMeta=gpuValue=gpuMeta=tempValue=batteryValue=deviceValue=kernelValue=fpkValue=profileValue=stamp=rootValue=logValue=null;cpuBar=batteryBar=null;activeModeValue=activeModeMeta=activeModeChip=null;
        switch(p){case "CPU":cpuPage();break;case "GPU":gpuPage();break;case "PROFILES":profilesPage();break;case "KERNEL":kernelPage();break;case "LOG":logPage();break;default:overviewPage();}
        if(snapshot!=null)renderSnapshot(snapshot);refresh();
    }
    private void overviewPage(){
        title("DEVICE OVERVIEW / LIVE","Tu Galaxy A35","Estado del dispositivo y del ChristyKernel");themePicker();appearancePicker();immersionPicker();modeStatusCard();
        LinearLayout c=card();c.setBackground(t.heroDrawable());cap(c,"CPU LOAD");cpuValue=label("— %",38,t.text(),true);c.addView(cpuValue);cpuMeta=label("Esperando telemetría…",12,t.secondary(),false);c.addView(cpuMeta);cpuBar=meter(c);add(body,c);
        LinearLayout row=new LinearLayout(this);LinearLayout g=card(),th=card();cap(g,"GRAPHICS");gpuValue=label("—",20,t.text(),true);g.addView(gpuValue);gpuMeta=label("GPU telemetry",10,t.secondary(),false);g.addView(gpuMeta);cap(th,"THERMAL");tempValue=label("—",20,t.text(),true);th.addView(tempValue);row.addView(g,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1);rp.leftMargin=d(10);row.addView(th,rp);add(body,row);
        LinearLayout bat=card();cap(bat,"BATTERY");batteryValue=label("—",21,t.text(),true);bat.addView(batteryValue);batteryBar=meter(bat);add(body,bat);
        LinearLayout dev=card();cap(dev,"DEVICE IDENTITY");deviceValue=label(Build.MANUFACTURER+" "+Build.MODEL,14,t.text(),true);dev.addView(deviceValue);kernelValue=label("Kernel: —",12,t.secondary(),false);dev.addView(kernelValue);add(body,dev);stamp=label("Lectura pendiente",10,t.secondary(),false);stamp.setGravity(Gravity.CENTER);body.addView(stamp);
    }
    private void themePicker(){
        LinearLayout c=card();LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(label("TEMA",10,t.accent(),true));Spinner s=new Spinner(this);String[] names={"Classic Plum","Girly","One UI"};s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));String current=Actions.prefs(this).getString("theme","classic");s.setSelection("girly".equals(current)?1:"oneui".equals(current)?2:0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,d(40),1);lp.leftMargin=d(12);r.addView(s,lp);
        s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){String val=pos==1?"girly":pos==2?"oneui":"classic";if(!val.equals(Actions.prefs(Main.this).getString("theme","classic"))){Actions.prefs(Main.this).edit().putString("theme",val).apply();recreate();}}});c.addView(r);add(body,c);
    }
    private void appearancePicker(){
        LinearLayout c=card();LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(label("APARIENCIA",10,t.accent(),true));String cur=Actions.prefs(this).getString("appearance","auto");String[] vals={"auto","light","dark"},names={"Auto","Claro","Oscuro"};
        for(int i=0;i<3;i++){final String val=vals[i];Button b=button(names[i],cur.equals(val));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,d(36));lp.leftMargin=d(5);r.addView(b,lp);b.setOnClickListener(v->{Actions.prefs(this).edit().putString("appearance",val).apply();recreate();});}c.addView(r);add(body,c);
    }
    private void immersionPicker(){LinearLayout c=card();LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.addView(label("PANTALLA INMERSIVA",10,t.accent(),true),new LinearLayout.LayoutParams(0,-2,1));Switch sw=new Switch(this);sw.setChecked(immersive);sw.setText(immersive?"ACTIVA":"DESACTIVADA");sw.setOnCheckedChangeListener((v,on)->{immersive=on;Actions.prefs(this).edit().putBoolean("immersive",on).apply();applyImmersive();});r.addView(sw);c.addView(r);add(body,c);}
    private void modeStatusCard(){
        LinearLayout c=card();cap(c,"MODO ACTUAL DEL TELÉFONO");
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        activeModeValue=label("Consultando kernel…",22,t.text(),true);
        row.addView(activeModeValue,new LinearLayout.LayoutParams(0,-2,1));
        activeModeChip=label("LEYENDO",9,t.accent(),true);activeModeChip.setPadding(d(10),d(7),d(10),d(7));
        activeModeChip.setBackground(t.rounded(t.surfaceAlt(),t.stroke(),18));row.addView(activeModeChip);
        c.addView(row);gap(c,5);
        activeModeMeta=label("Esperando lectura de /sys/kernel/fpk",11,t.secondary(),false);c.addView(activeModeMeta);
        add(body,c);
    }

    private void cpuPage(){title("PROCESSOR","CPU monitor","Telemetría real expuesta por Android y el kernel");LinearLayout c=card();cap(c,"CPU UTILIZATION");cpuValue=label("— %",38,t.text(),true);c.addView(cpuValue);cpuMeta=label("Núcleos · frecuencia · governor",12,t.secondary(),false);c.addView(cpuMeta);cpuBar=meter(c);add(body,c);info("GOVERNOR ACTUAL","Se muestra como diagnóstico. El kernel FPK actual no ofrece un control validado para cambiar governors.");}
    private void gpuPage(){title("GRAPHICS","GPU monitor","Estado visible de la interfaz Mali/Samsung");LinearLayout c=card();cap(c,"GPU STATUS");gpuValue=label("Buscando interfaz…",21,t.text(),true);c.addView(gpuValue);gpuMeta=label("Frecuencia: —",12,t.secondary(),false);c.addView(gpuMeta);add(body,c);info("CONTROL GPU","La GPU continúa bajo control del driver Samsung y Game Booster. No se escriben nodos Mali no validados.");}
    private void profilesPage(){
        lastProfileUiKey=snapshot==null?"":snapshot.cpuProfile+"|"+snapshot.cpuCapabilities;
        title("FPK PERFORMANCE","Perfiles de rendimiento","Elige un perfil y aplícalo al kernel con autorización root.");
        LinearLayout active=card();cap(active,"PERFIL ACTIVO EN EL KERNEL");profileValue=label(snapshot==null?"Leyendo…":Core.profileLabel(snapshot.cpuCapabilities,snapshot.cpuProfile),18,t.text(),true);active.addView(profileValue);add(body,active);
        boolean readBlocked=snapshot!=null&&snapshot.fpkPresent&&!snapshot.fpkReadable;
        for(String p:Core.PROFILES){final String profile=p;boolean supported=!readBlocked&&snapshot!=null&&Core.supportsProfile(snapshot.cpuCapabilities,p);boolean writable=RootAccess.isKnownProfile(p);
            LinearLayout c=card();cap(c,p);c.addView(label(Core.profileDescription(p,snapshot==null?null:snapshot.cpuCapabilities),12,t.secondary(),false));
            boolean isActive=snapshot!=null&&snapshot.fpkReadable&&Core.isProfileActive(snapshot.cpuCapabilities,snapshot.cpuProfile,p);
            String state=readBlocked?"Lectura bloqueada: no se puede validar":!supported?"No anunciado por este kernel":!writable?"No implementado":isActive?"ACTIVO":"Disponible";
            TextView status=label(state,10,readBlocked?t.secondary():!supported||!writable?t.secondary():t.accent(),true);status.setPadding(0,d(8),0,0);c.addView(status);
            Button apply=button(isActive?"Perfil activo":"Aplicar "+p,true);
            apply.setEnabled(supported&&writable&&!isActive);apply.setAlpha(apply.isEnabled()?1f:0.45f);
            apply.setOnClickListener(v->confirmApply(profile));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,d(44));lp.topMargin=d(10);c.addView(apply,lp);add(body,c);
        }
        info("ACCESO Y DIAGNÓSTICO",readBlocked
            ?"Los nodos FPK existen, pero Android bloquea su lectura para esta aplicación. No se marcarán perfiles como compatibles ni activos hasta recuperar acceso de lectura. Aplicar cambios sigue requiriendo root."
            :"Aplicar requiere root (KernelSU, Magisk u otro proveedor compatible). La lectura sin root depende de los permisos Unix y de la política SELinux de la ROM.");
    }
    private void kernelPage(){
        title("SYSTEM INFORMATION","Kernel lab","Identidad, ABI FPK y privilegios");LinearLayout c=card();cap(c,"DEVICE / KERNEL");
        deviceValue=label(Build.MANUFACTURER+" "+Build.MODEL,14,t.text(),true);c.addView(deviceValue);kernelValue=label("Linux "+(snapshot==null?"—":snapshot.kernel),12,t.secondary(),false);c.addView(kernelValue);add(body,c);
        LinearLayout f=card();cap(f,"FPK SYSFS ABI");fpkValue=label(snapshot==null?"Comprobando…":(Core.connectionLabel(snapshot)+"\n\nPerfil: "+snapshot.cpuProfile+"\n\nCapacidades:\n"+snapshot.cpuCapabilities+"\n\nprofile: "+snapshot.profileReadDetail+"\ncapabilities: "+snapshot.capabilitiesReadDetail),11,t.text(),false);f.addView(fpkValue);add(body,f);
        LinearLayout r=card();cap(r,"PRIVILEGIOS");rootValue=label("Root no comprobado. Se solicitará autorización al aplicar un perfil.",12,t.secondary(),false);r.addView(rootValue);
        Button check=button("Comprobar acceso root",false);check.setOnClickListener(v->checkRoot());r.addView(check);add(body,r);
        info("SEGURIDAD","La app solo escribe /sys/kernel/fpk/profile con nombres permitidos. No cambia voltajes, overclock, límites térmicos, arranque ni protecciones Samsung.");
    }
    private void logPage(){title("DIAGNOSTICS","Registro local","Historial de lecturas y operaciones FPK");LinearLayout c=card();logValue=label(Actions.prefs(this).getString("log","Todavía no hay registros."),11,t.text(),false);logValue.setTypeface(android.graphics.Typeface.MONOSPACE);c.addView(logValue);add(body,c);Button clear=button("Limpiar registro local",false);clear.setOnClickListener(v->{Actions.prefs(this).edit().remove("log").apply();showPage("LOG");});add(body,clear);}
    private void confirmApply(String p){new AlertDialog.Builder(this).setTitle("Aplicar "+p+"?").setMessage("Se solicitará root y se escribirá únicamente el perfil FPK. Después se leerá el nodo para verificarlo.").setNegativeButton("Cancelar",null).setPositiveButton("Aplicar",(a,b)->applyProfile(p)).show();}
    private void applyProfile(String p){
        if(!RootAccess.isKnownProfile(p)){toast("Perfil no implementado.");return;}setBusy(true);
        new Thread(()->{RootAccess.Result result=RootAccess.applyProfile(p,snapshot==null?null:snapshot.cpuCapabilities);Core.Snapshot after=null;try{after=Core.inspect();}catch(Exception ignored){}final Core.Snapshot s=after;
            runOnUiThread(()->{setBusy(false);if(s!=null){snapshot=s;renderSnapshot(s);}
                if(result.success&&s!=null&&Core.kernelProfileName(s.cpuCapabilities,p)!=null&&Core.kernelProfileName(s.cpuCapabilities,p).equals(s.cpuProfile)){Actions.log(this,"Perfil aplicado y verificado: "+p);toast("Kernel confirmó: "+p);}
                else{String detail=result.output.isEmpty()?"El kernel no confirmó el cambio.":result.output;Actions.log(this,"Fallo al aplicar "+p+": "+detail);new AlertDialog.Builder(this).setTitle("No se pudo aplicar").setMessage(detail+"\n\nSin root autorizado, Android no permite escribir en sysfs.").setPositiveButton("OK",null).show();}
                showPage("PROFILES");});
        },"fpk-profile-write").start();
    }
    private void checkRoot(){setBusy(true);new Thread(()->{RootAccess.Result r=RootAccess.checkRoot();runOnUiThread(()->{setBusy(false);String m=r.success&&r.output.contains("uid=0")?"Acceso root confirmado: "+r.output:"Root no disponible o no autorizado: "+r.output;if(rootValue!=null)rootValue.setText(m);Actions.log(this,m);toast(r.success?"Root confirmado":"Root no disponible");});},"fpk-root-check").start();}
    private void setBusy(boolean b){busy=b;if(b)toast("Procesando solicitud…");}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void refresh(){
        if(busy)return;busy=true;int battery=-1;
        try{Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));int l=i==null?-1:i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);int sc=i==null?100:i.getIntExtra(BatteryManager.EXTRA_SCALE,100);if(l>=0&&sc>0)battery=l*100/sc;}catch(Exception ignored){}
        final int pct=battery;new Thread(()->{Core.Snapshot s=null;try{s=Core.inspect();}catch(Exception e){android.util.Log.e("FPK-Manager","Read failed",e);}final Core.Snapshot value=s;
            runOnUiThread(()->{busy=false;if(value==null){if(stamp!=null)stamp.setText("Lectura no disponible");return;}boolean profileChanged=selected.equals("PROFILES")&&!lastProfileUiKey.equals(value.cpuProfile+"|"+value.cpuCapabilities);
                snapshot=value;
                if(profileChanged){body.removeAllViews();profilesPage();styleNav();}
                renderSnapshot(value);if(batteryValue!=null)batteryValue.setText(pct<0?"No disponible":pct+" %");if(batteryBar!=null)batteryBar.setProgress(Math.max(0,pct));if(stamp!=null)stamp.setText("Actualizado "+new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new Date()));});
        },"fpk-telemetry").start();
    }
    private void renderSnapshot(Core.Snapshot s){
        String usage=s.cpuUsage<0?"No disponible":s.cpuUsage+" %";
        if(cpuValue!=null)cpuValue.setText(usage);if(cpuMeta!=null)cpuMeta.setText(s.cpuCores+" núcleos · "+s.cpuFrequency+" · "+s.cpuGovernor);if(cpuBar!=null)cpuBar.setProgress(Math.max(0,s.cpuUsage));
        if(gpuValue!=null)gpuValue.setText(s.gpuPresent?"Interfaz detectada":"No disponible");if(gpuMeta!=null)gpuMeta.setText(s.gpuInfo);if(tempValue!=null)tempValue.setText(s.temperature);
        if(deviceValue!=null)deviceValue.setText(Build.MANUFACTURER+" "+Build.MODEL);if(kernelValue!=null)kernelValue.setText("Linux "+s.kernel);
        if(fpkValue!=null)fpkValue.setText(Core.connectionLabel(s)+"\nPerfil: "+s.cpuProfile+"\nCapacidades: "+s.cpuCapabilities+
            "\n\nprofile: "+s.profileReadDetail+"\ncapabilities: "+s.capabilitiesReadDetail);
        if(profileValue!=null)profileValue.setText(s.fpkReadable?Core.profileLabel(s.cpuCapabilities,s.cpuProfile):"No legible · "+Core.connectionLabel(s));
        boolean anyNode=s.profileNodeState==Core.NodeState.READABLE||s.profileNodeState==Core.NodeState.BLOCKED||
            s.capabilitiesNodeState==Core.NodeState.READABLE||s.capabilitiesNodeState==Core.NodeState.BLOCKED;
        if(activeModeValue!=null)activeModeValue.setText(s.fpkReadable?Core.profileLabel(s.cpuCapabilities,s.cpuProfile):
            s.fpkPresent?"Perfil no legible":anyNode?"Interfaz FPK incompleta":
            (s.profileNodeState==Core.NodeState.MISSING&&s.capabilitiesNodeState==Core.NodeState.MISSING?"Sin interfaz FPK":"Estado no verificable"));
        if(activeModeMeta!=null)activeModeMeta.setText(Core.connectionLabel(s));
        if(activeModeChip!=null){
            String state=s.fpkReadable?"CONECTADO":s.fpkPresent?"ACCESO BLOQUEADO":anyNode?"PARCIAL":
                (s.profileNodeState==Core.NodeState.MISSING&&s.capabilitiesNodeState==Core.NodeState.MISSING?"SIN ABI":"NO VERIFICABLE");
            activeModeChip.setText(state);
            activeModeChip.setTextColor(s.fpkReadable?t.accent():s.fpkPresent?t.secondary():t.secondary());
        }
        if(logValue!=null)logValue.setText(Actions.prefs(this).getString("log","Todavía no hay registros."));
    }
    private void showFatal(Throwable e){TextView v=label("FPK Manager no pudo iniciar.\n\n"+e.getClass().getSimpleName()+": "+e.getMessage(),14,Color.WHITE,false);v.setPadding(d(24),d(30),d(24),d(30));v.setBackgroundColor(Color.rgb(20,18,27));setContentView(v);}
}
