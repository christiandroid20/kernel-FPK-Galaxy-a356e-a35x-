# ChristyKernel FPK Performance Foundation

This document defines reproducible, opt-in memory-performance experiments,
separate from the default FPK stock-baseline build.

## Variant matrix

- `fpk-stock`: FPK CPU control layer enabled; Samsung memory reclaim and ZRAM defaults.
- `fpk-mglru`: same build with the Samsung source's existing Multi-Gen LRU enabled
  through `CONFIG_LRU_GEN_ENABLED=y`.
- `fpk-performance`: MGLRU enabled plus `CONFIG_ZRAM_DEF_COMP_LZ4=y`, selecting
  LZ4 as the kernel default ZRAM codec.

Each feature is checked against the actual downloaded Samsung source and verified
after `olddefconfig`. The build fails closed if Kconfig symbols or dependencies
are missing. No codec or MGLRU setting is silently assumed.

## Important runtime qualification

The LZ4 choice sets the kernel's default ZRAM compressor. Android init/fstab scripts
may override `/sys/block/zramX/comp_algorithm` during boot. Verify the live value
on the device before attributing any runtime result to LZ4. LZ4 prioritizes speed;
it may trade compression ratio against Samsung's LZO-RLE default. This is an A/B
candidate, not a guaranteed improvement.

## Scope and safety

This phase does not change Mali DDK/kbase, GPU OPPs, voltages, GPU thermal trips,
Samsung EMS, schedutil, Uclamp, SELinux, vendor graphics libraries, or thermal
protections. It does not add overclocking or undervolting.

## Required A/B validation

Compare the same firmware, kernel config except the tested feature, ambient
temperature, display settings, app/game scene and test duration. Capture:

- `/proc/meminfo`, `/proc/vmstat`, memory PSI and ZRAM `mm_stat`;
- live `comp_algorithm` and ZRAM compression ratio;
- frame-time percentiles and 1% lows for repeatable emulator/game scenes;
- app launch/resume time and background-app reclaim behavior;
- CPU/GPU frequency, thermal zones, battery current and temperature.

Run at least three repetitions per configuration and compare medians. Keep each
variant experimental unless it improves memory-pressure behavior without
regressing sustained frame times, thermals, battery drain, or app stability.

## GPU source audit

Every build now inventories the exact downloaded Samsung source before compilation
and writes `dist/gpu-source-audit.txt`. The report records matching DTS/DTSI and
Mali/Exynos driver files, source hashes, and surrounding declarations. It is
read-only by design. The workflow requires both a GPU device-tree match and a
Mali/Exynos driver match before accepting the build artifacts; if compilation
fails later, the diagnostic upload still includes the report.

A source match is not yet a tuning patch. Review the Android 15, 16, and 17
reports independently before changing GPU OPP thresholds, polling, CPU/GPU
coupling, CAL/ASV behavior, or thermal policy.

## Next kernel phases

1. Review source-verified Mali kbase/Exynos GPU devfreq reports and design an FPK GPU QoS layer.
2. Scheduler/EMS/Uclamp coordination based on actual Samsung hooks.
3. Verify Samsung init behavior for ZRAM and test codec selection at runtime.
4. GPU userspace driver integration belongs to custom ROM userspace, not kernel.
