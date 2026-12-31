# ChristyKernel — Premium Efficiency Roadmap

Status: preparation and audit only. No performance tuning is enabled by this document.

## Product target

Make the Galaxy A35 feel responsive and polished in normal use while keeping battery life, thermal behavior, Samsung compatibility, and sustained performance as first-class requirements.

The goal is not permanent maximum clocks. It is low input-to-response latency, stable frame pacing, short and bounded boost behavior, predictable thermal control, and low idle power.

## Supported firmware lanes

Keep each lane independent and identify it by the exact Samsung source SHA and matching firmware PDA/bootloader:
- Android 15, SM-A356E U4 (A356EXXU4BYDC).
- Android 16, SM-A356E U5 (A356EXXU5CYI8).
- Android 17, SM-A356E (A356EXXSCEZK2).

Never transplant boot, vendor_boot, dtbo, vbmeta, GPU firmware, or vendor userspace libraries between lanes.

## Phase 0 — Build integrity

- Validate the Samsung source archive SHA-256 before extraction.
- Validate host tools and Android toolchain/sysroot separately.
- Run shell syntax checks, Python compilation, mkcompile_h self-test, and config checks before compiling.
- Keep the kernel identity exclusively in LOCALVERSION; do not inject branding into the kernel build timestamp.
- Verify exact kernelrelease, image headers, DTB/DTBO outputs, module ABI and checksums.
- Keep the boot-image packer separate from the kernel build; use only the exact matching firmware image set.

Exit gate: all static checks pass for each selected source lane. No boot or flash package is inferred from a raw Image.

## Phase 1 — Read-only hardware baseline

Run tools/fpk_baseline.sh on the exact stock firmware before changing tuning. Capture:
- CPU policy tables, current clocks, governors, policy limits, idle-state residency and scheduler counters.
- Every discoverable devfreq device, its governor, current/min/max clocks and transition statistics.
- Mali/kbase and GPU cooling interfaces, thermal zones, trip points and cooling-device states.
- Memory pressure, reclaim counters, ZRAM configuration/statistics and block queue settings.
- Battery voltage/current/temperature, display/GPU userspace properties and firmware fingerprint.

Do not write to sysfs as part of baseline collection. Save separate logs per firmware lane and device state.

## Phase 2 — CPU responsiveness without waste

Audit all cpufreq policies and the Exynos EMS/scheduler configuration before changing behavior.
- Preserve Samsung schedutil/EMS and input booster until measurements show a specific problem.
- Use only OPPs present in the device's own CPU frequency tables.
- Prefer bounded transient boost and prompt release over a permanent high minimum frequency.
- Keep Balanced as the native default; keep PowerSave conservative; do not claim Gaming or Galaxy S modes improve GPU performance until measured.
- Do not change voltage tables or add unsupported undervolt/overclock controls.

Exit gate: improved or unchanged interaction latency with no idle-power regression and no extra thermal throttling.

## Phase 3 — Mali-G68 graphics path

Treat the stack as separate layers:
1. Mali Valhall DDK/kernel kbase driver.
2. Samsung devfreq/DVFS, OPP tables and GPU cooling integration.
3. GPU firmware and secure-world dependencies.
4. Android userspace EGL/OpenGL ES and Vulkan libraries/HAL.

Do not replace the stack with PanVK or blobs from another SoC/firmware merely because a version number is higher. First record the exact DDK/interface version, firmware dependencies, userspace ABI and Android loader compatibility for each supported lane.

Candidate optimizations are limited to measured, OEM-supported behavior: frequency transition latency, governor responsiveness, GPU idle/clock gating, CPU/GPU QoS coordination, memory bandwidth requests and cooling integration. Never bypass thermal cooling or create new OPP/voltage points.

Exit gate: graphics stack passes boot, UI composition, video playback, Vulkan/OpenGL conformance smoke tests, and sustained game tests without rendering faults or thermal regression.

## Phase 4 — Memory, storage and power

Only change a subsystem after baseline evidence identifies it as a bottleneck.
- ZRAM/reclaim: evaluate pressure, compression ratio and swap activity before changing algorithms or sizes.
- Storage: compare queue and F2FS behavior using repeatable app-launch/load tests; do not blindly switch schedulers or mount options.
- Power: preserve CPU/GPU idle, suspend, autosuspend and Samsung power services. Verify deep-sleep residency and overnight drain.
- Touch/audio/camera/modem: preserve Samsung drivers and service integration; treat regressions as release blockers.

## Phase 5 — Benchmark and stability gates

Use the same device, firmware, brightness, resolution, power mode, ambient temperature and workload for baseline and candidate builds. Run at least three comparable passes and include a sustained 15–20 minute load after thermal stabilization.

Record:
- Average FPS, 1% lows, frame-time percentiles and stutter count.
- CPU/GPU frequency, utilization, policy limits, thermal sensor readings and cooling states.
- Battery current/voltage and energy used per test.
- App launch/interaction latency and idle/deep-sleep residency.

Require repeatable gains, not a single best run. A candidate that raises peak FPS but worsens sustained frame pacing, temperature or energy per frame is not an improvement.

Minimum device regression: cold boot, repeated reboot, idle, suspend/resume, calls, mobile data, Wi-Fi, Bluetooth, GPS, camera, microphone, speakers, fingerprint, charging, USB, and multiple games.

## Release policy

- No compilation is considered a boot test.
- No AnyKernel ZIP is considered safe merely because its ZIP structure validates.
- Keep exact stock boot/recovery images and a tested rollback route.
- A15 U4, A16 U5 and A17 require independent validation.
- Never label a build stable until all applicable gates pass.
