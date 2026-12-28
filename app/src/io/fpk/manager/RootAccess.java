package io.fpk.manager;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Narrow root bridge: only writes an allowlisted FPK profile to one sysfs node. */
public final class RootAccess {
    private static final String NODE="/sys/kernel/fpk/profile";
    private static final Set<String> ALLOWED=new HashSet<>(Arrays.asList(
        "Galaxy S Mode","Gaming Mode","Balanced Mode","Interactive Mode","PowerSave Mode"));
    private RootAccess() {}
    public static final class Result {
        public final boolean success;
        public final String output;
        Result(boolean ok,String out){success=ok;output=out==null?"":out.trim();}
    }
    public static boolean isKnownProfile(String p){return ALLOWED.contains(p);}
    public static boolean isRootIdentity(String identity){return identity!=null&&(identity.contains("uid=0(")||identity.contains("uid=0 "));}
    public static Result checkRoot(){
        Result r=run("id",30);
        if(!r.success)return r;
        return isRootIdentity(r.output)?r:new Result(false,"su no elevó privilegios (uid distinto de 0): "+r.output);
    }
    public static Result applyProfile(String profile,String capabilities){
        if(!isKnownProfile(profile))return new Result(false,"Perfil no permitido o no implementado.");
        String kernelName=Core.kernelProfileName(capabilities,profile);
        if(kernelName==null)return new Result(false,"El kernel no anuncia un identificador compatible para este perfil.");
        String cmd="printf '%s\\n' '"+kernelName+"' > "+NODE+" && cat "+NODE;
        Result r=run(cmd,45);
        if(!r.success)return r;
        return kernelName.equals(r.output)?new Result(true,r.output):
            new Result(false,"El kernel no confirmó el perfil. Respuesta: "+r.output);
    }
    private static Result run(String command,int seconds){
        Process p=null;
        try{
            p=new ProcessBuilder("su","-c",command).redirectErrorStream(true).start();
            if(!p.waitFor(seconds,TimeUnit.SECONDS)){
                p.destroyForcibly();
                return new Result(false,"Tiempo agotado esperando autorización root o respuesta del kernel.");
            }
            StringBuilder out=new StringBuilder();
            try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
                String line;while((line=r.readLine())!=null){if(out.length()>3000)break;if(out.length()>0)out.append('\n');out.append(line);}
            }
            int code=p.exitValue();
            if(code!=0)return new Result(false,out.length()==0?"su terminó con código "+code:out.toString());
            return new Result(true,out.toString());
        }catch(Exception e){
            if(p!=null)p.destroyForcibly();
            return new Result(false,e.getClass().getSimpleName()+": "+String.valueOf(e.getMessage()));
        }
    }
}
