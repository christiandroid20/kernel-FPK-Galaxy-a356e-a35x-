# FPK Kernel Manager 0.5.0-dev
Native Android Java application for Samsung Galaxy A35 (SM-A356E).

- Full dark-plum / rose dashboard refresh.
- Overview, CPU, GPU, Kernel Lab and local diagnostics pages.
- Best-effort read-only telemetry; unavailable interfaces are shown honestly.
- No root requirement, shell execution, sysfs writes, boot-time tuning or bootloader-state spoofing.

## Build this app (not the kernel)
From repository root: `gradle --no-daemon :app:assembleDebug`.
APK output: `app/build/outputs/apk/debug/`.

GitHub Actions workflow: **FPK Manager APK — APP ONLY**. It compiles only the Android application. Kernel compilation is handled separately by **FPK A35 Kernel — KERNEL ONLY**.
