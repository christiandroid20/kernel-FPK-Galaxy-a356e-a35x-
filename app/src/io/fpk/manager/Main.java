package io.fpk.manager;
import android.app.*;import android.content.*;import android.os.*;import android.graphics.Color;import android.graphics.Typeface;import android.view.*;import android.widget.*;import java.util.*;import java.text.*;import java.io.PrintWriter;import java.io.StringWriter;
public class Main extends Activity{
 ThemeStyle t;LinearLayout body,nav,rootView;TextView cpu,gpu,temp,batt,device,kernel,fpk,stamp,cpuMeta,gpuMeta;ProgressBar cpuBar,battBar;String selected="OVERVIEW";boolean immersive=false,fpkInstalled=false;Handler h=new Handler(Looper.getMainLooper());boolean busy=false,ready=false;String startupFailure="";
 Runnable tick=new Runnable(){public void run(){refresh();h.postDelayed(this,2500);}};
 int d(int x){return t.dp(x);} LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(1);return x;}
 TextView label(String s,int z,int c,boolean b){TextView v=new TextView(this);v.setText(s);v.setTextSize(z);v.setTextColor(c);v.setTypeface(b?t.heading():t.body());v.setLetterSpacing(t.girly()?0.015f:t.oneui()?0f:0.025f);return v;}
 LinearLayout card(){LinearLayout x=col();x.setPadding(d(t.cardPad()),d(t.cardPad()-1),d(t.cardPad()),d(t.cardPad()-1));x.setBackground(t.rounded(t.surface(),t.stroke(),t.cardRadius()));return x;}
 void gap(LinearLayout p,int n){View v=new View(this);p.addView(v,new LinearLayout.LayoutParams(1,d(n)));}
 void add(LinearLayout p,View v){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,-2);q.bottomMargin=d(11);p.addView(v,q);}
 void cap(LinearLayout p,String s){p.addView(label(t.icon(s)+"   "+s,10,t.accent(),true));}
 ProgressBar meter(LinearLayout p){ProgressBar b=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);b.setMax(100);b.setProgressTintList(android.content.res.ColorStateList.valueOf(t.accent()));b.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(t.track()));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-1,d(8));q.topMargin=d(10);p.addView(b,q);return b;}
 public void onCreate(Bundle b){super.onCreate(b);try{t=ThemeStyle.from(this);configureSystemBars();shell();page("OVERVIEW");ready=true;}catch(Throwable e){android.util.Log.e("FPK-Manager","Fatal activity startup failure",e);ready=false;h.removeCallbacks(tick);showStartupFailure(e);}}
 void configureSystemBars(){Window w=getWindow();w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);w.setStatusBarColor(t.background());w.setNavigationBarColor(t.background());if(Build.VERSION.SDK_INT>=29){w.setStatusBarContrastEnforced(false);w.setNavigationBarContrastEnforced(false);}immersive=Actions.prefs(this).getBoolean("immersive",false);}
 void applyImmersive(){Window w=getWindow();View decor=w.getDecorView();if(Build.VERSION.SDK_INT>=30){WindowInsetsController ctl=decor.getWindowInsetsController();if(ctl!=null){ctl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);if(immersive)ctl.hide(WindowInsets.Type.systemBars());else ctl.show(WindowInsets.Type.systemBars());}}else{int flags=immersive?(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE):View.SYSTEM_UI_FLAG_LAYOUT_STABLE;decor.setSystemUiVisibility(flags);}if(rootView!=null)rootView.requestApplyInsets();}
 void setImmersiveMode(boolean enabled){immersive=enabled;Actions.prefs(this).edit().putBoolean("immersive",enabled).apply();applyImmersive();if(body!=null&&selected.equals("OVERVIEW"))page("OVERVIEW");}
 protected void onResume(){super.onResume();h.removeCallbacks(tick);if(ready)h.post(tick);}protected void onPause(){h.removeCallbacks(tick);super.onPause();}
 void shell(){LinearLayout root=col();rootView=root;root.setBackgroundColor(t.background());LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(d(19),d(16),d(19),d(12));
 TextView logo=label(t.mark(),23,t.background(),true);logo.setGravity(Gravity.CENTER);logo.setBackground(t.rounded(t.accent(),t.accent(),t.oneui()?14:t.girly()?23:15));head.addView(logo,new LinearLayout.LayoutParams(d(46),d(46)));
 LinearLayout brand=col();brand.setPadding(d(12),0,0,0);brand.addView(label("F P K  /  A 3 5",10,t.accent(),true));brand.addView(label("Kernel Manager",20,t.text(),true));head.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
 TextView ver=label("0.6.2 DEV",10,t.secondary(),true);ver.setPadding(d(10),d(7),d(10),d(7));ver.setBackground(t.rounded(t.surfaceAlt(),t.stroke(),20));head.addView(ver);root.addView(head);
 nav=new LinearLayout(this);nav.setPadding(d(12),d(5),d(12),d(12));String[] tabs={"OVERVIEW","CPU","GPU","KERNEL","LOG"};for(String s:tabs){Button b=new Button(this);b.setText(t.tab(s));b.setTag(s);b.setTextSize(t.oneui()?10:9);b.setTypeface(t.heading());b.setAllCaps(false);b.setMinWidth(0);b.setPadding(d(7),0,d(7),0);b.setOnClickListener(v->page(s));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,d(40),1);q.setMargins(d(3),0,d(3),0);nav.addView(b,q);}root.addView(nav);
 ScrollView sc=new ScrollView(this);sc.setFillViewport(true);body=col();body.setPadding(d(18),d(8),d(18),d(25));sc.addView(body);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
 TextView foot=label("CHRISTY VELA  ·  READ-ONLY TELEMETRY",9,t.secondary(),true);foot.setGravity(Gravity.CENTER);foot.setPadding(0,d(9),0,d(12));root.addView(foot);root.setOnApplyWindowInsetsListener((v,insets)->{int top=0,bottom=0;if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());top=bars.top;bottom=bars.bottom;}else{top=insets.getSystemWindowInsetTop();bottom=insets.getSystemWindowInsetBottom();}v.setPadding(0,top,0,bottom);return insets;});setContentView(root);styleNav();root.requestApplyInsets();root.post(()->applyImmersive());}
 void styleNav(){for(int i=0;i<nav.getChildCount();i++){Button b=(Button)nav.getChildAt(i);boolean a=String.valueOf(b.getTag()).equals(selected);b.setTextColor(a?t.background():t.text());b.setBackground(t.rounded(a?t.accent():t.surface(),t.stroke(),t.buttonRadius()));b.setElevation(a?d(t.oneui()?2:3):0);}}
 void title(String eyebrow,String heading,String sub){body.addView(label(t.icon(eyebrow)+"   "+eyebrow,10,t.accent(),true));gap(body,5);TextView h=label(heading,t.girly()?29:t.oneui()?25:27,t.text(),true);h.setTypeface(t.heading());body.addView(h);gap(body,4);body.addView(label(sub,12,t.secondary(),false));gap(body,17);}
 void info(String a,String b){LinearLayout c=card();cap(c,a);gap(c,7);c.addView(label(b,13,t.secondary(),false));add(body,c);}
 void page(String p){try{selected=p;body.removeAllViews();styleNav();switch(p){case"CPU":cpuPage();break;case"GPU":gpuPage();break;case"KERNEL":kernelPage();break;case"LOG":logPage();break;default:home();}refresh();}catch(Throwable e){android.util.Log.e("FPK-Manager","Page construction failed: "+p,e);ready=false;h.removeCallbacks(tick);showStartupFailure(e);}}
 void home(){title("DEVICE OVERVIEW / LIVE","Tu Galaxy A35","Telemetría de lectura · actualización automática");themePicker();appearancePicker();immersionPicker();LinearLayout c=card();c.setBackground(t.heroDrawable());cap(c,"CPU LOAD");cpu=label("— %",38,t.text(),true);c.addView(cpu);cpuMeta=label("Esperando lectura…",12,t.secondary(),false);c.addView(cpuMeta);cpuBar=meter(c);add(body,c);
 LinearLayout row=new LinearLayout(this);LinearLayout a=card(),b=card();cap(a,"GRAPHICS");gpu=label("—",21,t.text(),true);a.addView(gpu);gpuMeta=label("GPU telemetry",11,t.secondary(),false);a.addView(gpuMeta);cap(b,"THERMAL");temp=label("—",21,t.text(),true);b.addView(temp);row.addView(a,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,-2,1);q.leftMargin=d(10);row.addView(b,q);add(body,row);
 LinearLayout bat=card();cap(bat,"BATTERY");batt=label("—",22,t.text(),true);bat.addView(batt);battBar=meter(bat);add(body,bat);
 LinearLayout dev=card();cap(dev,"DEVICE IDENTITY");device=label("Detectando…",14,t.text(),true);dev.addView(device);kernel=label("Kernel: —",12,t.secondary(),false);dev.addView(kernel);add(body,dev);stamp=label("Última lectura pendiente",10,t.secondary(),false);stamp.setGravity(Gravity.CENTER);body.addView(stamp);}
 void themePicker(){LinearLayout c=card();c.setPadding(d(12),d(9),d(12),d(9));LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);TextView caption=label("TEMA",10,t.accent(),true);row.addView(caption);Spinner sp=new Spinner(this);String[] names={"Classic Plum","Girly","One UI"};ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);sp.setAdapter(ad);sp.setBackground(t.rounded(t.surfaceAlt(),t.stroke(),t.buttonRadius()));sp.setPadding(d(5),0,d(5),0);String current=Actions.prefs(this).getString("theme","classic");sp.setSelection(current.equals("girly")?1:current.equals("oneui")?2:0);LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,d(40),1);q.leftMargin=d(12);row.addView(sp,q);sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){String value=pos==1?"girly":pos==2?"oneui":"classic";if(!value.equals(Actions.prefs(Main.this).getString("theme","classic"))){Actions.prefs(Main.this).edit().putString("theme",value).apply();recreate();}}});c.addView(row);add(body,c);}
 void appearancePicker(){LinearLayout c=card();c.setPadding(d(12),d(8),d(12),d(8));LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.addView(label("APARIENCIA",10,t.accent(),true));String current=Actions.prefs(this).getString("appearance","auto");String[] values={"auto","light","dark"},labels={"Auto","☀","☾"};for(int i=0;i<3;i++){final String value=values[i];Button b=new Button(this);b.setText(labels[i]);b.setTextSize(11);b.setAllCaps(false);b.setMinWidth(0);b.setMinHeight(0);b.setPadding(d(9),0,d(9),0);b.setTextColor(current.equals(value)?t.background():t.text());b.setBackground(t.rounded(current.equals(value)?t.accent():t.surfaceAlt(),t.stroke(),t.buttonRadius()));LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(-2,d(34));q.leftMargin=d(6);row.addView(b,q);b.setOnClickListener(v->{Actions.prefs(Main.this).edit().putString("appearance",value).apply();recreate();});}c.addView(row);add(body,c);}
 void immersionPicker(){LinearLayout c=card();c.setPadding(d(12),d(7),d(12),d(7));LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);TextView txt=label("PANTALLA INMERSIVA",10,t.accent(),true);row.addView(txt,new LinearLayout.LayoutParams(0,-2,1));Switch sw=new Switch(this);sw.setText(immersive?"ACTIVA":"DESACTIVADA");sw.setTextSize(10);sw.setChecked(immersive);sw.setOnCheckedChangeListener((v,on)->setImmersiveMode(on));row.addView(sw);c.addView(row);add(body,c);}
 void featureCard(String heading,String detail){LinearLayout c=card();cap(c,heading);c.addView(label(detail,12,t.secondary(),false));TextView state=label(fpkInstalled?"Interfaz FPK detectada":"🔒 Disponible al instalar FPK Kernel",11,fpkInstalled?t.accent():t.secondary(),true);state.setPadding(0,d(8),0,0);c.addView(state);add(body,c);}
 void cpuPage(){title("PROCESSOR","CPU monitor","Carga y frecuencia disponibles para lectura");featureCard("GOBERNADOR CPU","Selector de gobernador y políticas de frecuencia. Se habilitará al detectar la interfaz compatible.");LinearLayout c=card();cap(c,"TOTAL UTILIZATION");cpu=label("— %",38,t.text(),true);c.addView(cpu);cpuMeta=label("Núcleos: — · Frecuencia: —",12,t.secondary(),false);c.addView(cpuMeta);cpuBar=meter(c);add(body,c);info("LECTURAS SEGURAS","Se consultan /proc y sysfs cuando Android permite leerlos. No se cambian voltajes, frecuencias, governors ni límites térmicos.");}
 void gpuPage(){title("GRAPHICS","GPU monitor","Estado visible del driver Mali");featureCard("MONITOR GPU","Frecuencia, actividad y métricas disponibles del controlador Mali.");LinearLayout c=card();cap(c,"GPU STATUS");gpu=label("Buscando interfaz…",21,t.text(),true);c.addView(gpu);gpuMeta=label("Frecuencia: —",12,t.secondary(),false);c.addView(gpuMeta);add(body,c);info("DISPONIBILIDAD","Depende de los nodos expuestos por el driver y los permisos del firmware. No se inventan métricas.");}
 void kernelPage(){title("SYSTEM INFORMATION","Kernel lab","Identidad e interfaces detectadas");featureCard("PERFIL DEL KERNEL","Selector Stock / Custom y opciones compatibles de FPK.");LinearLayout c=card();cap(c,"DEVICE");device=label("—",15,t.text(),true);c.addView(device);kernel=label("Kernel: —",12,t.secondary(),false);c.addView(kernel);add(body,c);LinearLayout f=card();cap(f,"FPK INTERFACE");fpk=label("Comprobando /sys/kernel/fpk…",13,t.text(),true);f.addView(fpk);add(body,f);info("MODO ACTUAL","Diagnóstico de solo lectura. No se ejecutan comandos root, no se escriben nodos sysfs y no se modifica el arranque.");}
 void logPage(){title("DIAGNOSTICS","Local activity","Registro de lecturas recientes");LinearLayout c=card();c.addView(label(Actions.prefs(this).getString("log","Todavía no hay registros."),11,t.text(),false));add(body,c);Button clear=new Button(this);clear.setText("Limpiar registro local");clear.setAllCaps(false);clear.setOnClickListener(v->{Actions.prefs(this).edit().remove("log").apply();page("LOG");});add(body,clear);}
 void showStartupFailure(Throwable error){
  StringWriter writer=new StringWriter();
  error.printStackTrace(new PrintWriter(writer));
  startupFailure="FPK Manager no pudo iniciar correctamente.\n\n"+error.getClass().getName()+": "+String.valueOf(error.getMessage())+"\n\n"+writer.toString();
  try{
   LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(28,36,28,28);root.setBackgroundColor(Color.rgb(20,18,27));
   TextView title=new TextView(this);title.setText("FPK Manager · diagnóstico");title.setTextColor(Color.WHITE);title.setTextSize(22);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);root.addView(title);
   TextView intro=new TextView(this);intro.setText("La interfaz encontró una excepción. La app permanece abierta para mostrar el detalle y copiarlo.");intro.setTextColor(Color.LTGRAY);intro.setTextSize(14);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.topMargin=18;root.addView(intro,ip);
   ScrollView scroll=new ScrollView(this);TextView trace=new TextView(this);trace.setText(startupFailure);trace.setTextColor(Color.rgb(255,210,220));trace.setTextSize(11);trace.setTypeface(Typeface.MONOSPACE);trace.setTextIsSelectable(true);trace.setPadding(14,14,14,14);trace.setBackgroundColor(Color.rgb(39,31,45));scroll.addView(trace);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,0,1);sp.topMargin=18;sp.bottomMargin=18;root.addView(scroll,sp);
   Button copy=new Button(this);copy.setText("Copiar diagnóstico");copy.setAllCaps(false);copy.setOnClickListener(v->{try{android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText("FPK Manager crash",startupFailure));Toast.makeText(this,"Diagnóstico copiado",Toast.LENGTH_SHORT).show();}}catch(Throwable ex){android.util.Log.e("FPK-Manager","Unable to copy diagnostics",ex);}});root.addView(copy,new LinearLayout.LayoutParams(-1,-2));
   setContentView(root);
  }catch(Throwable fallback){android.util.Log.e("FPK-Manager","Diagnostic screen failed",fallback);TextView plain=new TextView(this);plain.setText(startupFailure);plain.setTextColor(Color.WHITE);plain.setBackgroundColor(Color.BLACK);plain.setTextIsSelectable(true);plain.setPadding(20,20,20,20);setContentView(plain);}
 }
 void refresh(){
  if(busy||body==null)return;
  busy=true;
  // Battery sticky broadcast is read on the UI thread; telemetry stays on a worker.
  int pct=-1;
  try{
   Intent battery=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   int level=battery==null?-1:battery.getIntExtra(BatteryManager.EXTRA_LEVEL,-1);
   int scale=battery==null?100:battery.getIntExtra(BatteryManager.EXTRA_SCALE,100);
   if(level>=0&&scale>0)pct=level*100/scale;
  }catch(Throwable e){android.util.Log.e("FPK-Manager","Battery read failed",e);}
  final int batteryPct=pct;
  new Thread(()->{
   Core.Snapshot snapshot=null;
   Throwable failure=null;
   try{snapshot=Core.inspect();}catch(Throwable e){failure=e;android.util.Log.e("FPK-Manager","Telemetry inspection failed",e);}
   final Core.Snapshot s=snapshot;
   final Throwable error=failure;
   runOnUiThread(()->{
    busy=false;
    try{
     if(error!=null||s==null){
      if(stamp!=null)stamp.setText("Lectura no disponible · revisa el registro del sistema");
      return;
     }
     String usage=s.cpuUsage<0?"No disponible":s.cpuUsage+" %";
     if(cpu!=null)cpu.setText(usage);
     if(cpuBar!=null)cpuBar.setProgress(Math.max(0,s.cpuUsage));
     if(cpuMeta!=null)cpuMeta.setText(s.cpuCores+" núcleos · "+s.cpuFrequency);
     if(gpu!=null)gpu.setText(s.gpuPresent?"Interfaz detectada":"No disponible");
     if(gpuMeta!=null)gpuMeta.setText(s.gpuInfo);
     if(temp!=null)temp.setText(s.temperature);
     if(batt!=null)batt.setText(batteryPct<0?"No disponible":batteryPct+" %");
     if(battBar!=null)battBar.setProgress(Math.max(0,batteryPct));
     if(device!=null)device.setText(Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT);
     if(kernel!=null)kernel.setText("Linux "+s.kernel);
     fpkInstalled=s.fpkPresent;if(fpk!=null)fpk.setText("FPK CPU: "+(s.fpkPresent?"interfaz detectada":"no detectada")+"\nPerfil: "+s.cpuProfile+"\nCapacidades: "+s.cpuCapabilities);
     if(stamp!=null)stamp.setText("Actualizado "+new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new Date()));
     Actions.log(this,"Telemetry · CPU="+usage+" · GPU="+s.gpuPresent);
    }catch(Throwable e){android.util.Log.e("FPK-Manager","UI telemetry update failed",e);if(stamp!=null)stamp.setText("Error al actualizar telemetría");}
   });
  },"fpk-readonly").start();
 }
}