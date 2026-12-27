import io.fpk.manager.Core;

public class CoreTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        String sys = a[0];
        String d = Core.run(false, Core.detect(sys));
        check(d.contains("HAS_FPK=1") && d.contains("HAS_GPU=1"), d);
        for (Core.Profile p : Core.PROFILES) {
            String o = Core.run(false, Core.apply(sys, p.cpu, p.gpuMin, p.gpuMax));
            check(o.contains("CPU: " + p.cpu) && !o.contains("FALL") && !o.contains("no está"), o);
        }
        check(Core.run(false, Core.apply(sys, "balanced", 123, 0))
            .contains("123 no está en la tabla"), "tabla");
        String none = Core.run(false, Core.detect(sys + "/nada"));
        check(!none.contains("HAS_"), none);
        System.out.println("PRUEBAS OK");
    }
}
