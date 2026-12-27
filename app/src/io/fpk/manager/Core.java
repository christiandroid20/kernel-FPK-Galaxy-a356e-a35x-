package io.fpk.manager;

import java.io.*;

/** Scripts de shell y backend de privilegios. Sin dependencias de Android (probable en PC). */
public final class Core {
    public static final class Profile {
        public final String name, cpu;
        public final int gpuMin, gpuMax, refresh;
        public Profile(String n, String c, int min, int max, int r) {
            name = n; cpu = c; gpuMin = min; gpuMax = max; refresh = r;
        }
    }

    /* Valores PROVISIONALES: sin medir en el A35. GPU en kHz, dentro de la tabla stock. */
    public static final Profile[] PROFILES = {
        new Profile("Gaming", "gaming", 455000, 0, 1),
        new Profile("Ahorro de batería", "powersave", 0, 650000, 0),
        new Profile("Stock Galaxy S", "balanced", 0, 0, -1),
        new Profile("Ultra rendimiento", "performance", 552000, 0, 1),
    };

    public static String run(boolean root, String script) {
        try {
            Process p = new ProcessBuilder(root ? "su" : "sh")
                .redirectErrorStream(true).start();
            OutputStream o = p.getOutputStream();
            o.write((script + "\nexit\n").getBytes("UTF-8"));
            o.close();
            BufferedReader r = new BufferedReader(
                new InputStreamReader(p.getInputStream(), "UTF-8"));
            StringBuilder s = new StringBuilder();
            for (String l; (l = r.readLine()) != null; )
                s.append(l).append('\n');
            p.waitFor();
            return s.toString();
        } catch (Exception e) {
            return "ERROR: " + e.getMessage() + "\n";
        }
    }

    /** Detección de solo lectura. sys = "/sys" en el teléfono. */
    public static String detect(String sys) {
        return "S=" + sys + "\n"
            + "[ -r $S/kernel/fpk/profile ] && echo HAS_FPK=1\n"
            + "[ -r $S/kernel/gpu/gpu_freq_table ] && echo HAS_GPU=1\n"
            + "echo \"Kernel: $(uname -r)\"\n"
            + "[ -r $S/kernel/fpk/profile ] && echo \"Perfil CPU: $(cat $S/kernel/fpk/profile)\"\n"
            + "for d in $S/devices/system/cpu/cpufreq/policy*; do [ -r $d/scaling_cur_freq ] && echo \"CPU ${d##*/}: $(cat $d/scaling_cur_freq) kHz (máx $(cat $d/scaling_max_freq))\"; done\n"
            + "for f in gpu_clock gpu_min_clock gpu_max_clock; do [ -r $S/kernel/gpu/$f ] && echo \"$f: $(cat $S/kernel/gpu/$f)\"; done\n"
            + "for z in $S/class/thermal/thermal_zone*; do [ -r $z/temp ] && echo \"T $(cat $z/type): $(cat $z/temp)\"; done\n"
            + "true\n";
    }

    /** Aplica CPU y GPU. Libera los límites antes de fijar otros. Solo frecuencias listadas. */
    public static String apply(String sys, String cpu, int gpuMin, int gpuMax) {
        return "S=" + sys + "\nG=$S/kernel/gpu\n"
            + "if [ -w $S/kernel/fpk/profile ]; then echo " + cpu
            + " > $S/kernel/fpk/profile && echo \"CPU: $(cat $S/kernel/fpk/profile)\" || echo 'CPU: FALLÓ'; else echo 'CPU: no disponible'; fi\n"
            + "if [ -w $G/gpu_min_clock ] && [ -w $G/gpu_max_clock ]; then\n"
            + " echo 0 > $G/gpu_min_clock; echo 0 > $G/gpu_max_clock\n"
            + " T=\" $(cat $G/gpu_freq_table) \"\n"
            + " for p in max:" + gpuMax + " min:" + gpuMin + "; do k=${p%:*}; v=${p#*:}\n"
            + "  [ $v = 0 ] && { echo \"GPU $k: libre\"; continue; }\n"
            + "  case \"$T\" in *\" $v \"*) echo $v > $G/gpu_${k}_clock && echo \"GPU $k: $v\" || echo \"GPU $k: FALLÓ\";; *) echo \"GPU $k: $v no está en la tabla\";; esac\n"
            + " done\n"
            + "else echo 'GPU: no disponible'; fi\n";
    }
}
