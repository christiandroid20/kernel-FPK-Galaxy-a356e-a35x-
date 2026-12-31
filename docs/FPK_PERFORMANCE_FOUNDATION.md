# ChristyKernel FPK Performance Foundation

This document defines the first opt-in performance experiment. It is intentionally
separate from the default FPK stock-baseline build.

## Variant matrix

- `fpk-stock`: FPK CPU control layer enabled; Samsung memory reclaim defaults.
- `fpk-performance`: same kernel source and FPK layer, with the Samsung source's
  existing Multi-Gen LRU enabled through `CONFIG_LRU_GEN_ENABLED=y`.

The performance variant is opt-in and must be built separately for Android 15 U4,
Android 16 U5 and Android 17. The build fails closed if the source does not expose
the expected MGLRU Kconfig symbol or if `CONFIG_LRU_GEN=y` is unavailable.

## Scope and safety

This phase does not change Mali DDK/kbase, GPU OPPs, voltages, GPU thermal trips,
Samsung EMS, schedutil, Uclamp, SELinux, vendor graphics libraries or ZRAM codec.
It does not add overclocking or undervolting. Those require source-level review
and device measurements.

## Required A/B validation

Compare the same firmware, kernel config except MGLRU, ambient temperature,
display settings, app/game scene and test duration. Capture:

- `/proc/meminfo`, `/proc/vmstat`, memory PSI and zram `mm_stat`;
- frame-time percentiles and 1% lows for repeatable emulator/game scenes;
- app launch/resume time and background-app reclaim behavior;
- CPU/GPU frequency, thermal zones, battery current and temperature.

Run at least three repetitions per configuration and compare medians. Keep the
variant experimental unless it improves memory-pressure behavior without
regressing sustained frame times, thermals or battery drain.

## Next kernel phases

1. Source-verified Mali kbase/Exynos GPU devfreq audit and FPK GPU QoS design.
2. Scheduler/EMS/Uclamp coordination based on actual Samsung hooks.
3. ZRAM codec A/B tests based on Android init configuration and runtime stats.
4. GPU userspace driver integration belongs to custom ROM userspace, not kernel.
