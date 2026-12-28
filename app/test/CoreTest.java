package io.fpk.manager;

/** Plain JVM smoke tests so the repository's lightweight javac workflows can run them. */
public final class CoreTest {
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args){
        check("No disponible".equals(Core.read("/path/that/does/not/exist")),"missing path");
        long[] counters=Core.parseCpuCounters("cpu 100 20 30 40 5 6 7 8");
        check(counters!=null&&counters[0]==216L&&counters[1]==45L,"aggregate cpu counters");
        check(Core.parseCpuCounters("cpu0 1 2 3 4 5")==null,"reject cpu0 row");
        check(Core.parseCpuCounters("cpu 1 2 nope 4 5")==null,"reject malformed counters");
        check(Core.parseCpuCounters(null)==null,"reject null counters");
        String caps="api=2\ncpu_profiles=Galaxy S Mode,Gaming Mode,Balanced Mode,Interactive Mode,PowerSave Mode,Undervolt Mode\nundervolt=unsupported_no_validated_voltage_control\n";
        check(Core.supportsProfile(caps,"Galaxy S Mode"),"find API 2 profile");
        check("Galaxy S Mode".equals(Core.kernelProfileName(caps,"Galaxy S Mode")),"preserve API 2 token");
        check(Core.supportsProfile(caps,"Undervolt Mode"),"kernel advertises unsupported undervolt entry");
        check(!Core.supportsProfile(caps,"Unknown"),"reject unknown profile");
        String legacy="api=1\\ncpu_profiles=balanced,interactive,gaming,powersave,performance\\n";
        check("performance".equals(Core.kernelProfileName(legacy,"Galaxy S Mode")),"map Galaxy S Mode to legacy performance");
        check("gaming".equals(Core.kernelProfileName(legacy,"Gaming Mode")),"map Gaming Mode to legacy gaming");
        check("balanced".equals(Core.kernelProfileName(legacy,"Balanced Mode")),"map Balanced Mode to legacy balanced");
        check("interactive".equals(Core.kernelProfileName(legacy,"Interactive Mode")),"map Interactive Mode to legacy interactive");
        check("powersave".equals(Core.kernelProfileName(legacy,"PowerSave Mode")),"map PowerSave Mode to legacy powersave");
        check(!Core.supportsProfile(legacy,"Undervolt Mode"),"legacy ABI does not expose undervolt");
        check(Core.supportsProfile(caps,"Undervolt Mode"),"kernel advertises undervolt name");
        check(!Core.supportsProfile(caps,"Unknown"),"reject unknown profile");
        check(!Core.isUndervoltSupported(caps),"undervolt remains unsupported");
        check(RootAccess.isRootIdentity("uid=0(root) gid=0(root)"),"recognize root identity");
        check(!RootAccess.isRootIdentity("uid=2000(shell) gid=2000(shell)"),"reject shell identity");
        check(RootAccess.isKnownProfile("Galaxy S Mode"),"allow known writable profile");
        check(RootAccess.isKnownProfile("PowerSave Mode"),"allow powersave profile");
        check(!RootAccess.isKnownProfile("Undervolt Mode"),"never write unsupported undervolt");
        check(!RootAccess.isKnownProfile("x' ; reboot"),"reject arbitrary shell input");
        check(Core.profileDescription("Undervolt Mode","undervolt=unsupported").contains("No disponible"),"honest unsupported label");
        check(Core.profileDescription("Gaming Mode","").contains("Samsung Game Booster"),"honest GPU semantics");
        System.out.println("FPK Manager core tests: PASS");
    }
}
