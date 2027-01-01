package io.fpk.manager;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;

/** Read-only telemetry and FPK ABI discovery. */
public final class Core {
    public static final String PROFILE_NODE="/sys/kernel/fpk/profile";
    public static final String CAPABILITIES_NODE="/sys/kernel/fpk/capabilities";
    public static final String[] PROFILES={"Galaxy S Mode","Gaming Mode","Balanced Mode","Interactive Mode","PowerSave Mode","Undervolt Mode"};
    private static long previousTotal=-1,previousIdle=-1;
    private Core(){}
    public enum NodeState { READABLE, BLOCKED, MISSING, UNKNOWN, ERROR }
    public static final class NodeRead {
        public final NodeState state;
        public final String value,detail;
        public final boolean present;
        NodeRead(NodeState s,String v,String d,boolean p){state=s;value=v;detail=d;present=p;}
        public boolean isReadable(){return state==NodeState.READABLE;}
    }
    public static final class Snapshot {
        public final String kernel,cpuFrequency,gpuFrequency,temperature,cpuProfile,cpuCapabilities,gpuInfo,cpuGovernor;
        public final boolean fpkPresent,fpkReadable,gpuPresent;
        public final NodeState profileNodeState,capabilitiesNodeState;
        public final String profileReadDetail,capabilitiesReadDetail;
        public final int cpuUsage,cpuCores;
        Snapshot(String k,String cf,String gf,String t,String p,String c,String g,String gov,boolean f,boolean gpu,int usage,int cores){
            this(k,cf,gf,t,p,c,g,gov,f?NodeState.READABLE:NodeState.MISSING,
                 f?NodeState.READABLE:NodeState.MISSING,f,f,gpu,usage,cores,"","");
        }
        Snapshot(String k,String cf,String gf,String t,String p,String c,String g,String gov,
                 NodeState ps,NodeState cs,boolean f,boolean readable,boolean gpu,int usage,int cores,
                 String pd,String cd){
            kernel=k;cpuFrequency=cf;gpuFrequency=gf;temperature=t;cpuProfile=p;cpuCapabilities=c;gpuInfo=g;cpuGovernor=gov;
            profileNodeState=ps;capabilitiesNodeState=cs;fpkPresent=f;fpkReadable=readable;gpuPresent=gpu;
            cpuUsage=usage;cpuCores=cores;profileReadDetail=pd;capabilitiesReadDetail=cd;
        }
    }
    public static String read(String path){
        File f=new File(path);
        try{
            if(!f.isFile()||!f.canRead())return "No disponible";
            StringBuilder out=new StringBuilder();
            try(BufferedReader r=new BufferedReader(new FileReader(f))){
                String line;while((line=r.readLine())!=null){if(out.length()>4096)break;if(out.length()>0)out.append('\n');out.append(line);}
            }
            String value=out.toString().trim();return value.isEmpty()?"No disponible":value;
        }catch(IOException|SecurityException e){return "No disponible";}
    }
    /**
     * Reads an FPK sysfs endpoint without relying on File.canRead(), which can
     * conflate Unix mode bits, SELinux policy and framework access checks.
     */
    public static NodeRead readNode(String path){
        StringBuilder out=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new FileReader(path))){
            String line;
            while((line=r.readLine())!=null){
                if(out.length()>4096)break;
                if(out.length()>0)out.append('\n');
                out.append(line);
            }
            String value=out.toString().trim();
            if(value.isEmpty())return new NodeRead(NodeState.ERROR,"","El nodo respondió vacío.",true);
            return new NodeRead(NodeState.READABLE,value,"Lectura correcta.",true);
        }catch(SecurityException e){
            return new NodeRead(NodeState.BLOCKED,"",safeMessage(e),true);
        }catch(IOException e){
            String message=safeMessage(e);
            String lower=message.toLowerCase(Locale.ROOT);
            if(lower.contains("eacces")||lower.contains("eperm")||lower.contains("permission denied")||
               lower.contains("operation not permitted")){
                return new NodeRead(NodeState.BLOCKED,"",message,true);
            }
            if(lower.contains("enoent")||lower.contains("no such file")||lower.contains("not found")){
                return new NodeRead(NodeState.MISSING,"",message,false);
            }
            boolean present=false;
            try{present=new File(path).exists();}catch(SecurityException ignored){}
            return new NodeRead(present?NodeState.ERROR:NodeState.UNKNOWN,"",message,present);
        }
    }
    private static String safeMessage(Exception e){
        String m=e.getMessage();
        return m==null||m.trim().isEmpty()?e.getClass().getSimpleName():m;
    }
    private static String firstLine(String path){
        String v=read(path);if("No disponible".equals(v))return v;
        int n=v.indexOf('\n');return n<0?v:v.substring(0,n).trim();
    }
    static long[] parseCpuCounters(String line){
        if(line==null)return null;String[] f=line.trim().split("\\s+");
        if(f.length<5||!"cpu".equals(f[0]))return null;
        try{
            long total=0;for(int i=1;i<f.length;i++){long v=Long.parseLong(f[i]);if(v<0||Long.MAX_VALUE-total<v)return null;total+=v;}
            long idle=Long.parseLong(f[4]);if(f.length>5)idle+=Long.parseLong(f[5]);
            return new long[]{total,idle};
        }catch(NumberFormatException e){return null;}
    }
    private static boolean supportsExactProfile(String caps,String profile){
        if(caps==null||profile==null)return false;
        for(String line:caps.split("\\n"))if(line.startsWith("cpu_profiles=")){
            for(String p:line.substring(13).split(","))if(profile.equals(p.trim()))return true;
            return false;
        }
        return false;
    }
    /** Resolve a UI label to the exact token advertised by either FPK ABI generation. */
    public static String kernelProfileName(String caps,String profile){
        if(supportsExactProfile(caps,profile))return profile;
        if(profile==null)return null;
        String legacy;
        switch(profile){
            case "Galaxy S Mode": legacy="performance"; break;
            case "Gaming Mode": legacy="gaming"; break;
            case "Balanced Mode": legacy="balanced"; break;
            case "Interactive Mode": legacy="interactive"; break;
            case "PowerSave Mode": legacy="powersave"; break;
            default: return null;
        }
        return supportsExactProfile(caps,legacy)?legacy:null;
    }
    public static boolean supportsProfile(String caps,String profile){
        return kernelProfileName(caps,profile)!=null;
    }
    /** Compare a kernel-reported token with the visible profile, including legacy API 1 names. */
    public static boolean isProfileActive(String caps,String currentProfile,String profile){
        String token=kernelProfileName(caps,profile);
        return token!=null&&token.equals(currentProfile);
    }
    /** Return the UI label for the active profile, preserving unknown kernel tokens for diagnosis. */
    public static String profileLabel(String caps,String currentProfile){
        if(currentProfile==null||currentProfile.trim().isEmpty()||"No disponible".equals(currentProfile))return "No disponible";
        for(String profile:PROFILES)if(isProfileActive(caps,currentProfile,profile))return profile;
        return currentProfile;
    }
    public static boolean isUndervoltSupported(String caps){
        if(caps==null)return false;
        for(String line:caps.split("\\n"))if(line.startsWith("undervolt="))return "supported".equalsIgnoreCase(line.substring(10).trim());
        return false;
    }
    public static String profileDescription(String p,String caps){
        if(caps==null)return "Esperando las capacidades del kernel…";
        String mapped=kernelProfileName(caps,p);
        boolean legacy=mapped!=null&&!mapped.equals(p);
        if("Galaxy S Mode".equals(p))return legacy?"ABI heredado: solicita un mínimo de CPU cercano al 70% del máximo por política; sujeto a límites Samsung.":"Solicita el OPP de CPU más alto ya existente. No añade frecuencias ni cambia voltajes.";
        if("Gaming Mode".equals(p))return legacy?"ABI heredado: solicita mínimo 50% y máximo 90% de CPU; no controla GPU ni Game Booster.":"Solicita el OPP de CPU más alto existente. La GPU y Samsung Game Booster siguen bajo control Samsung.";
        if("Balanced Mode".equals(p))return "Libera las peticiones FPK y conserva la gestión nativa Samsung de CPU, EMS y térmica.";
        if("Interactive Mode".equals(p))return legacy?"ABI heredado: solicita un mínimo de CPU cercano al 40% del máximo por política.":"Conserva el comportamiento nativo Samsung y su input booster; no fuerza una frecuencia fija.";
        if("PowerSave Mode".equals(p))return legacy?"ABI heredado: limita el máximo de CPU a cerca del 70% de la frecuencia máxima de cada política.":"Limita el máximo al segundo OPP válido por debajo del más alto, cuando existe.";
        if("Undervolt Mode".equals(p))return isUndervoltSupported(caps)?"El kernel declara soporte; falta validar el control de voltaje.":"No disponible: el kernel actual declara undervolt=unsupported.";
        return "Perfil desconocido.";
    }
    private static String first(String... paths){for(String p:paths){String v=read(p);if(!"No disponible".equals(v))return v;}return "No disponible";}
    private static int cpuUsage(){
        long[] c=parseCpuCounters(firstLine("/proc/stat"));if(c==null)return -1;
        long total=c[0],idle=c[1];int result=-1;
        if(previousTotal>=0&&total>previousTotal&&idle>=previousIdle){long dt=total-previousTotal,di=idle-previousIdle;result=(int)Math.max(0,Math.min(100,((dt-Math.min(dt,di))*100)/dt));}
        previousTotal=total;previousIdle=idle;return result;
    }
    private static int countCores(){
        File[] fs=new File("/sys/devices/system/cpu").listFiles();int n=0;
        if(fs!=null)for(File f:fs)if(f.getName().matches("cpu[0-9]+"))n++;return n;
    }
    private static String cpuFrequency(){
        File[] fs=new File("/sys/devices/system/cpu").listFiles();long sum=0;int n=0;
        if(fs!=null)for(File f:fs)if(f.getName().matches("cpu[0-9]+")){
            String v=read(f.getAbsolutePath()+"/cpufreq/scaling_cur_freq");
            try{if(!"No disponible".equals(v)){sum+=Long.parseLong(v.split("\\s+")[0]);n++;}}catch(NumberFormatException ignored){}
        }
        return n==0?"No disponible":String.format(Locale.US,"%.0f MHz promedio",sum/(double)n/1000.0);
    }
    private static String temperature(){
        File[] fs=new File("/sys/class/thermal").listFiles();double hot=Double.NEGATIVE_INFINITY;String type="";
        if(fs!=null)for(File f:fs)if(f.getName().startsWith("thermal_zone")){
            String raw=read(f.getAbsolutePath()+"/temp");
            try{double v=Double.parseDouble(raw.split("\\s+")[0]);if(v>1000)v/=1000.0;if(v>-20&&v<150&&v>hot){hot=v;type=read(f.getAbsolutePath()+"/type");}}catch(Exception ignored){}
        }
        return hot==Double.NEGATIVE_INFINITY?"No disponible":String.format(Locale.US,"%.1f °C%s",hot,"No disponible".equals(type)?"":" · "+type);
    }
    public static Snapshot inspect(){
        NodeRead pNode=readNode(PROFILE_NODE),cNode=readNode(CAPABILITIES_NODE);
        String p=pNode.isReadable()?pNode.value:"No disponible";
        String c=cNode.isReadable()?cNode.value:"No disponible";
        String g=first("/sys/class/kgsl/kgsl-3d0/gpuclk","/sys/kernel/gpu/gpu_clock","/sys/kernel/gpu/gpu_freq","/sys/devices/platform/11800000.mali/clock");
        String table=read("/sys/kernel/gpu/gpu_freq_table"),k=read("/proc/sys/kernel/osrelease");
        String gov=read("/sys/devices/system/cpu/cpufreq/policy0/scaling_governor");
        boolean f=pNode.present&&cNode.present,readable=pNode.isReadable()&&cNode.isReadable();
        boolean gpu=!"No disponible".equals(g)||!"No disponible".equals(table);
        return new Snapshot(k,cpuFrequency(),g,temperature(),p,c,gpu?"Frecuencia: "+g+"\nTabla: "+table:"No se encontró una interfaz GPU legible",
            gov,pNode.state,cNode.state,f,readable,gpu,cpuUsage(),countCores(),pNode.detail,cNode.detail);
    }
    /** Distinguish an absent ABI from an existing sysfs node blocked by SELinux or permissions. */
    public static String connectionLabel(Snapshot s){
        if(s==null)return "FPK: esperando lectura";
        if(s.fpkReadable){
            String api="desconocida";
            for(String line:s.cpuCapabilities.split("\\n"))if(line.startsWith("api=")){api=line.substring(4).trim();break;}
            return "FPK conectado · ABI "+api;
        }
        if(s.fpkPresent){
            if(s.profileNodeState==NodeState.BLOCKED||s.capabilitiesNodeState==NodeState.BLOCKED)
                return "FPK detectado · lectura bloqueada por permisos/SELinux";
            return "FPK detectado · error de lectura de la interfaz";
        }
        boolean onePresent=s.profileNodeState==NodeState.READABLE||s.profileNodeState==NodeState.BLOCKED||
            s.capabilitiesNodeState==NodeState.READABLE||s.capabilitiesNodeState==NodeState.BLOCKED;
        if(onePresent)return "FPK parcialmente detectado · falta un nodo de la ABI";
        if(s.profileNodeState==NodeState.MISSING&&s.capabilitiesNodeState==NodeState.MISSING)
            return "FPK no detectado · los nodos ABI no existen";
        return "FPK no verificable · Android no permite comprobar la interfaz";
    }
    public static String inventory(Snapshot s){
        return "Kernel: "+s.kernel+"\nCPU: "+s.cpuUsage+"%\nNúcleos: "+s.cpuCores+"\nFrecuencia CPU: "+s.cpuFrequency+
            "\nGovernor: "+s.cpuGovernor+"\nTemperatura: "+s.temperature+"\nInterfaz FPK: "+(s.fpkPresent?"detectada":"no detectada")+
            "\nPerfil: "+s.cpuProfile+"\nInterfaz GPU: "+(s.gpuPresent?"detectada":"no detectada");
    }
}
