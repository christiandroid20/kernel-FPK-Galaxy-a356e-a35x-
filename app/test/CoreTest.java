import io.fpk.manager.Core;

public class CoreTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(Core.hasFpkIdentity("#1 SMP PREEMPT ChristyKernel Sun Dec 27 14:17:00 CST 2026"),
              "ChristyKernel identity should be detected");
        check(!Core.hasFpkIdentity("#1 SMP PREEMPT OtherKernel Sun Dec 27 14:17:00 CST 2026"),
              "other kernels must not be detected as FPK");
        check(!Core.hasFpkIdentity("#1 SMP PREEMPT ChristyKernelized Sun Dec 27 14:17:00 CST 2026"),
              "partial marker must not match");
        check(!Core.hasFpkIdentity(null), "null uname version");
        Core.Snapshot s = Core.inspect();
        check(s != null, "snapshot");
        String report = Core.inventory(s);
        check(report.contains("Identidad FPK"), report);
        check(report.contains("Interfaz CPU FPK"), report);
        check(Core.read("/path/that/does/not/exist").equals("No disponible"), "missing path");
        System.out.println("PRUEBAS OK");
    }
}
