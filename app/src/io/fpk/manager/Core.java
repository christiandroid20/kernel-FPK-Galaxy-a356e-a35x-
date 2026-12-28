package io.fpk.manager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;

/** Live, read-only hardware inventory. No shell, root, or sysfs writes. */
public final class Core {
    private static long previousTotal = -1, previousIdle = -1;
    private Core() {}

    public static final class Snapshot {
        public final String kernel, cpuFrequency, gpuFrequency, temperature;
        public final String cpuProfile, cpuCapabilities, gpuInfo;
        public final boolean fpkPresent, gpuPresent;
        public final int cpuUsage, cpuCores;
        Snapshot(String k, String cf, String gf, String t, String p, String c,
                 String g, boolean f, boolean gpu, int usage, int cores) {
            kernel=k; cpuFrequency=cf; gpuFrequency=gf; temperature=t;
            cpuProfile=p; cpuCapabilities=c; gpuInfo=g;
            fpkPresent=f; gpuPresent=gpu; cpuUsage=usage; cpuCores=cores;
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
                out.append(line).append(' ');
            }
        } catch (IOException e) { return "No disponible"; }
        String value=out.toString().trim();
        return value.isEmpty() ? "No disponible" : value;
    }

    private static String readFirstLine(String path) {
        File file = new File(path);
        if (!file.isFile() || !file.canRead()) return "No disponible";
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line = reader.readLine();
            return line == null || line.trim().isEmpty() ? "No disponible" : line.trim();
        } catch (IOException | SecurityException e) {
            return "No disponible";
        }
    }

    /** Parse only the aggregate "cpu" row, never the following cpu0/cpu1 rows. */
    static long[] parseCpuCounters(String line) {
        if (line == null) return null;
        String[] fields = line.trim().split("\\s+");
        if (fields.length < 5 || !"cpu".equals(fields[0])) return null;
        try {
            long total = 0;
            for (int i = 1; i < fields.length; i++) {
                long value = Long.parseLong(fields[i]);
                if (value < 0 || Long.MAX_VALUE - total < value) return null;
                total += value;
            }
            long idle = Long.parseLong(fields[4]);
            if (fields.length > 5) idle += Long.parseLong(fields[5]);
            return new long[] { total, idle };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String first(String... paths) {
        for (String path : paths) {
            String value=read(path);
            if (!"No disponible".equals(value)) return value;
        }
        return "No disponible";
    }

    private static int cpuUsage() {
        long[] counters = parseCpuCounters(readFirstLine("/proc/stat"));
        if (counters == null) return -1;
        long total = counters[0], idle = counters[1];
        int result = -1;
        if (previousTotal >= 0 && total > previousTotal && idle >= previousIdle) {
            long dt = total - previousTotal;
            long di = idle - previousIdle;
            result = (int) Math.max(0, Math.min(100, ((dt - Math.min(dt, di)) * 100) / dt));
        }
        previousTotal = total;
        previousIdle = idle;
        return result;
    }

    private static int countCores() {
        File root=new File("/sys/devices/system/cpu");
        File[] files=root.listFiles();
        int count=0;
        if (files != null) for (File f:files)
            if (f.getName().matches("cpu[0-9]+")) count++;
        return count;
    }

    private static String cpuFrequency() {
        File root=new File("/sys/devices/system/cpu");
        File[] cpus=root.listFiles();
        long sum=0; int n=0;
        if (cpus != null) for (File cpu:cpus) {
            if (!cpu.getName().matches("cpu[0-9]+")) continue;
            String value=read(cpu.getAbsolutePath()+"/cpufreq/scaling_cur_freq");
            if ("No disponible".equals(value)) continue;
            try { sum+=Long.parseLong(value.split("\\s+")[0]); n++; }
            catch (NumberFormatException ignored) {}
        }
        return n==0 ? "No disponible" : String.format(Locale.US,"%.0f MHz promedio",sum/(double)n/1000.0);
    }

    private static String temperature() {
        File root=new File("/sys/class/thermal");
        File[] zones=root.listFiles();
        double hottest=Double.NEGATIVE_INFINITY; String hottestName="";
        if (zones != null) for (File zone:zones) {
            if (!zone.getName().startsWith("thermal_zone")) continue;
            String raw=read(zone.getAbsolutePath()+"/temp");
            try {
                double v=Double.parseDouble(raw.split("\\s+")[0]);
                if (v > 1000) v/=1000.0;
                if (v > -20 && v < 150 && v > hottest) {
                    hottest=v; hottestName=read(zone.getAbsolutePath()+"/type");
                }
            } catch (Exception ignored) {}
        }
        return hottest==Double.NEGATIVE_INFINITY ? "No disponible"
            : String.format(Locale.US,"%.1f °C%s",hottest,
                "No disponible".equals(hottestName) ? "" : " · "+hottestName);
    }

    public static Snapshot inspect() {
        String p=read("/sys/kernel/fpk/profile");
        String c=read("/sys/kernel/fpk/capabilities");
        String g=first("/sys/class/kgsl/kgsl-3d0/gpuclk",
            "/sys/kernel/gpu/gpu_clock","/sys/kernel/gpu/gpu_freq",
            "/sys/devices/platform/11800000.mali/clock");
        String table=read("/sys/kernel/gpu/gpu_freq_table");
        String k=read("/proc/sys/kernel/osrelease");
        boolean f=!"No disponible".equals(p) || !"No disponible".equals(c);
        boolean gpu=!"No disponible".equals(g) || !"No disponible".equals(table);
        return new Snapshot(k,cpuFrequency(),g,temperature(),p,c,
            gpu ? ("Frecuencia: "+g+"\nTabla: "+table) : "No se encontró una interfaz GPU legible",
            f,gpu,cpuUsage(),countCores());
    }

    public static String inventory(Snapshot s) {
        return "Kernel: "+s.kernel+"\nCPU: "+s.cpuUsage+"%\nNúcleos: "+s.cpuCores
            +"\nFrecuencia CPU: "+s.cpuFrequency+"\nTemperatura: "+s.temperature
            +"\nInterfaz FPK: "+(s.fpkPresent?"detectada":"no detectada")
            +"\nInterfaz GPU: "+(s.gpuPresent?"detectada":"no detectada")
            +"\n\nLecturas de solo lectura; no se modificó el sistema.";
    }
}
