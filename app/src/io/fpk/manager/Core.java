package io.fpk.manager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

/** Inventario de solo lectura: nunca ejecuta shell, su ni escribe en sysfs. */
public final class Core {
    private Core() {}
    public static final class Snapshot {
        public final String kernel, cpuProfile, cpuCapabilities, gpuInfo;
        public final boolean fpkPresent, gpuPresent;
        Snapshot(String k, String p, String c, String g, boolean f, boolean gpu) {
            kernel=k; cpuProfile=p; cpuCapabilities=c; gpuInfo=g;
            fpkPresent=f; gpuPresent=gpu;
        }
    }
    public static String read(String path) {
        File f = new File(path);
        if (!f.isFile() || !f.canRead()) return "No disponible";
        StringBuilder out = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String line;
            while ((line=r.readLine()) != null) {
                if (out.length() > 2048) break;
                out.append(line).append('\n');
            }
        } catch (IOException e) { return "No disponible"; }
        return out.toString().trim();
    }
    public static Snapshot inspect() {
        String p=read("/sys/kernel/fpk/profile");
        String c=read("/sys/kernel/fpk/capabilities");
        String g=read("/sys/kernel/gpu/gpu_freq_table");
        String k=read("/proc/sys/kernel/osrelease");
        return new Snapshot(k,p,c,g,
            !"No disponible".equals(p) || !"No disponible".equals(c),
            !"No disponible".equals(g));
    }
    public static String inventory(Snapshot s) {
        StringBuilder b=new StringBuilder();
        b.append("Kernel: ").append(s.kernel).append('\n');
        b.append("Interfaz FPK CPU: ").append(s.fpkPresent ? "detectada" : "no detectada").append('\n');
        if (s.fpkPresent) b.append("Perfil: ").append(s.cpuProfile)
            .append("\nCapacidades: ").append(s.cpuCapabilities).append('\n');
        b.append("Interfaz GPU: ").append(s.gpuPresent ? "detectada (solo lectura)" : "no detectada");
        b.append("\n\nModo seguro: diagnóstico sin root; no se modifica el sistema.");
        return b.toString();
    }
}
