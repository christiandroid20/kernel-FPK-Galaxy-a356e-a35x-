# SUSFS Samsung 5.15 patchsets

The build selects exactly one directory from the verified Samsung source archive SHA-256:

| Android / One UI | Kernel | Patchset |
|---|---:|---|
| Android 15 / One UI 7 | 5.15.153 | oneui7-5.15.153 |
| Android 16 / One UI 8 | 5.15.180 | oneui8-5.15.180 |
| Android 17 / One UI 9 | 5.15.197 | oneui9-5.15.197 |

Each manifest is intentionally `port_pending`. This scaffolding does not contain SUSFS code and does not claim that any version is integrated.

## Build behavior

- `SUSFS=0` (default): run the source compatibility audit, select the matching patchset, write `dist/susfs-integration-report.json`, and continue the existing build unchanged. No SUSFS patch is applied.
- `SUSFS=1`: require a manifest marked `ready`, a full pinned upstream commit, exact source identity, patch SHA-256 values, and successful `git apply --check` for every patch before applying any hunk. Pending or mismatched patchsets fail closed before compilation.

Do not change a manifest to `ready` until the actual Samsung source tree has been audited, all hunks manually adapted, and the security review completed. Never remove or weaken DEFEX, KDP/KDP_NS, RKP, PROCA, CFI, or SELinux Enforcing. No destructive `sed` transformations are permitted.

## Required port review

Review at minimum `fs/open.c`, `fs/namei.c`, `fs/namespace.c`, `fs/proc/task_mmu.c`, `fs/proc/base.c`, and `fs/proc/cmdline.c` independently for each source version. The requested Christy ISO authorization hook remains pending semantic review; do not add it to SUSFS until the function contract and call context are verified.

The selected baseline is SUSFS v2.4.0, `simonpunk/susfs4ksu:gki-android13-5.15`, pinned to commit `35502a890473569883e58e5a0c986c7dbffaddfa`. This is a shared upstream baseline only; it is not yet a port for any of the three Samsung trees. The runner rejects any manifest that changes this pin without an explicit reviewed update.

## Samsung reference warning

WildKernels' Samsung integration is useful as a compatibility reference, and it confirms an SM-A356E One UI 8/8.5 build path. However, its current integration workflow deletes DEFEX blocks from `fs/open.c`, edits KDP_NS handling in `fs/namespace.c`, and disables Samsung KDP/RKP/DEFEX config symbols when SUSFS is enabled. Those steps violate FPK's security-preservation requirements and must **not** be copied. FPK must adapt SUSFS around the OEM security code, or reject the hunk if coexistence cannot be demonstrated.

## Device-specific reference selection

- Android 16 / One UI 8 uses WildKernels' `SM-A356E-Oneui8` Samsung source branch as the device reference. Its Makefile identifies kernel `5.15.180`; `SM-A356E-Oneui8.5` is also listed in their build matrix.
- The current `WildKernels/kernel_patches/samsung` directory does not contain an `SM-A356E-Oneui8` or `SM-A356E-Oneui8.5` override directory. The A35 build therefore relies on the generic SUSFS patch path plus the common Samsung preparation in `.github/actions/susfs-patches/action.yml`.
- Android 15 / One UI 7 and Android 17 / One UI 9 are FPK-native ports. Reuse the upstream SUSFS v2.4.0 implementation and the Samsung integration method only as a guide; adapt each patch against its own verified source archive and retain OEM security code.
- The WildKernels preparation step deletes `CONFIG_SECURITY_DEFEX` blocks in `fs/open.c` (and selected branches in `fs/namei.c`), edits `CONFIG_KDP_NS` logic in `fs/namespace.c`, and its build workflow disables Samsung KDP/RKP/DEFEX config symbols when SUSFS is enabled. FPK explicitly rejects these transformations.
- The A35 One UI 8 reference source has live DEFEX logic in `fs/open.c` and KDP_NS-dependent mount handling in `fs/namespace.c`. These are compatibility constraints, not disposable conflicts.

No A15/A17 patch has been authored from these references alone. A patchset remains `port_pending` until the corresponding FPK Samsung source tree is used to produce and verify the exact diff.
