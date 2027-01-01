# FPK Kernel Manager 0.6.6-dev — no-root ABI diagnostics

Native Android Java manager for Samsung Galaxy A35 (SM-A356E).

- Retains the 0.6.4 design system unchanged: Classic Plum, Girly and One UI, plus the existing light/dark appearance selector.
- Adds a live current-mode card to the home screen. It reports a readable active profile only when both FPK sysfs endpoints can be read; if nodes exist but SELinux/permissions block access, it reports that state separately from a missing ABI.
- Live CPU, thermal, battery and available GPU telemetry.
- Reads the FPK ABI from /sys/kernel/fpk/profile and /sys/kernel/fpk/capabilities, classifying readable, blocked, missing and indeterminate endpoints without trusting File.canRead().
- Resolves visible profile labels to the exact token advertised by either the current API 2 ABI or the legacy API 1 ABI.
- Adds profile selection and a narrowly scoped root bridge for the FPK profile node.
- Applies only implemented profiles and verifies the kernel readback.
- Shows Undervolt as unavailable while the current kernel reports unsupported.
- Keeps automatic boot-time tuning disabled.

## Privileges

Sysfs writes require root authorization. The app uses su -c only for a fixed allowlist of profile names and the single FPK profile node. It does not accept arbitrary shell input. Reading without root depends on the ROM's Unix permissions and SELinux policy. If both nodes exist but access is denied, the app now reports “FPK detectado · lectura bloqueada por permisos/SELinux” instead of claiming that FPK is absent. The APK cannot override SELinux or grant itself access. Profile writes require root authorization; success is reported only after reading back the requested profile.

## Kernel profile semantics

- Galaxy S Mode: highest existing CPU OPP.
- Gaming Mode: highest existing CPU OPP; Samsung Game Booster retains GPU/game tuning.
- Balanced Mode: native Samsung CPU policy.
- Interactive Mode: native Samsung policy/input booster.
- PowerSave Mode: second-highest valid CPU OPP when available.
- Undervolt Mode: unsupported by the current kernel.

Galaxy S/Gaming currently share the same CPU action, and Balanced/Interactive both retain native Samsung behavior. The UI describes this honestly rather than claiming six independently tuned modes.

## Build

Run `gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug` from the repository root. The manual core workflow also runs the plain-JVM ABI and root-allowlist smoke tests. This builds the Android app only, not the kernel.

## Release identity

- Version name: `0.6.6-dev` (version code 14).
- The existing Classic Plum, Girly and One UI assets and screen structure are retained; this update wires the profile controls to the kernel ABI without redesigning the interface. CI compiles and runs the ABI/root allowlist smoke tests and checks that privileged process execution stays isolated in `RootAccess.java`.
