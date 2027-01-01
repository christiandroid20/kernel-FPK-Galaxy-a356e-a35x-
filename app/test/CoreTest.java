package io.fpk.manager;

/** Plain JVM smoke tests for the FPK ABI and privileged profile allowlist. */
public final class CoreTest {
    private static void check(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
    public static void main(String[] args){
        check("No disponible".equals(Core.read("/path/that/does/not/exist")),"missing path");

        long[] counters=Core.parseCpuCounters("cpu 100 20 30 40 5 6 7 8");
        check(counters!=null&&counters[0]==216L&&counters[1]==45L,"aggregate cpu counters");
        check(Core.parseCpuCounters("cpu0 1 2 3 4 5")==null,"reject cpu0 row");
        check(Core.parseCpuCounters("cpu 1 2 nope 4 5")==null,"reject malformed counters");
        check(Core.parseCpuCounters(null)==null,"reject null counters");

        String api2="api=2\ncpu_profiles=Galaxy S Mode,Gaming Mode,Balanced Mode,Interactive Mode,PowerSave Mode,Undervolt Mode\nundervolt=unsupported_no_validated_voltage_control\n";
        check(Core.supportsProfile(api2,"Galaxy S Mode"),"find API 2 profile");
        check(Core.isProfileActive(api2,"Galaxy S Mode","Galaxy S Mode"),"recognize active API 2 profile");
        check("Gaming Mode".equals(Core.profileLabel(api2,"Gaming Mode")),"preserve API 2 UI profile label");
        check("Galaxy S Mode".equals(Core.kernelProfileName(api2,"Galaxy S Mode")),"preserve API 2 token");
        check(Core.supportsProfile(api2,"Undervolt Mode"),"detect unsupported API 2 entry");
        check(!Core.isUndervoltSupported(api2),"undervolt stays unsupported");
        check(Core.profileDescription("Gaming Mode",api2).contains("Samsung Game Booster"),"accurate API 2 gaming description");

        String api1="api=1\ncpu_profiles=balanced,interactive,gaming,powersave,performance\n";
        check("performance".equals(Core.kernelProfileName(api1,"Galaxy S Mode")),"map Galaxy S Mode to legacy performance");
        check(Core.isProfileActive(api1,"performance","Galaxy S Mode"),"recognize active legacy Galaxy S profile");
        check("Galaxy S Mode".equals(Core.profileLabel(api1,"performance")),"show legacy profile as friendly UI label");
        check(!Core.isProfileActive(api1,"balanced","Galaxy S Mode"),"do not mark a different legacy profile active");
        check("gaming".equals(Core.kernelProfileName(api1,"Gaming Mode")),"map Gaming Mode to legacy gaming");
        check("balanced".equals(Core.kernelProfileName(api1,"Balanced Mode")),"map Balanced Mode to legacy balanced");
        check("interactive".equals(Core.kernelProfileName(api1,"Interactive Mode")),"map Interactive Mode to legacy interactive");
        check("powersave".equals(Core.kernelProfileName(api1,"PowerSave Mode")),"map PowerSave Mode to legacy powersave");
        check(!Core.supportsProfile(api1,"Undervolt Mode"),"legacy ABI does not expose undervolt");
        Core.Snapshot connected=new Core.Snapshot("5.15","—","—","—","performance",api1,"—","—",true,false,0,8);
        check(Core.connectionLabel(connected).contains("FPK conectado · ABI 1"),"report connected legacy ABI");
        Core.Snapshot partial=new Core.Snapshot("5.15","—","—","—","No disponible",api1,"—","—",
            Core.NodeState.MISSING,Core.NodeState.READABLE,false,false,false,0,8,"No such file","Lectura correcta");
        check(Core.connectionLabel(partial).contains("parcialmente detectado"),"do not report partial ABI as connected");
        Core.Snapshot blocked=new Core.Snapshot("5.15","—","—","—","No disponible","No disponible","—","—",
            Core.NodeState.BLOCKED,Core.NodeState.BLOCKED,true,false,false,0,8,"Permission denied","Permission denied");
        check(Core.connectionLabel(blocked).contains("lectura bloqueada"),"report existing nodes blocked by SELinux or permissions");
        check(blocked.fpkPresent&&!blocked.fpkReadable,"blocked nodes are present but not readable");
        check(Core.readNode("/path/that/does/not/exist").state==Core.NodeState.MISSING,"classify missing FPK node");

        check(Core.profileDescription("Gaming Mode",api1).contains("50%"),"accurate legacy gaming description");

        check(RootAccess.isRootIdentity("uid=0(root) gid=0(root)"),"recognize root identity");
        check(!RootAccess.isRootIdentity("uid=2000(shell) gid=2000(shell)"),"reject shell identity");
        check(RootAccess.isKnownProfile("Galaxy S Mode"),"allow known writable profile");
        check(RootAccess.isKnownProfile("PowerSave Mode"),"allow powersave profile");
        check(!RootAccess.isKnownProfile("Undervolt Mode"),"never write unsupported undervolt");
        check(!RootAccess.isKnownProfile("x' ; reboot"),"reject arbitrary shell input");

        check(Core.profileDescription("Undervolt Mode",api2).contains("No disponible"),"honest unsupported undervolt label");
        System.out.println("FPK Manager core tests: PASS");
    }
}
