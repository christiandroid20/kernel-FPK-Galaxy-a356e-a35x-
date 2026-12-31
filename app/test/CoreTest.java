import io.fpk.manager.Core;

public class CoreTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(Core.hasFpkIdentity("5.15.153-FPK-ChristyKernel(ChristyGaming18/christiandroid20)"),
              "ChristyKernel identity should be detected in uname -r");
        check(!Core.hasFpkIdentity("5.15.153-OtherKernel"),
              "other kernels must not be detected as FPK");
        check(!Core.hasFpkIdentity("5.15.153-FPK-ChristyKernelized"),
              "partial marker must not match");
        check(!Core.hasFpkIdentity(null), "null uname release");
        Core.Snapshot s = Core.inspect();
        check(s != null, "snapshot");
        String report = Core.inventory(s);
        check(report.contains("Identidad FPK"), report);
        check(report.contains("Interfaz CPU FPK"), report);
        check(Core.read("/path/that/does/not/exist").equals("No disponible"), "missing path");
        System.out.println("PRUEBAS OK");
    }
}
