import io.fpk.manager.Core;

public class CoreTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        Core.Snapshot s = Core.inspect();
        check(s != null, "snapshot");
        String report = Core.inventory(s);
        check(report.contains("Modo seguro"), report);
        check(Core.read("/path/that/does/not/exist").equals("No disponible"), "missing path");
        System.out.println("PRUEBAS OK");
    }
}
