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

The upstream ref is `simonpunk/susfs4ksu:gki-android13-5.15`. Each ready manifest must pin the exact 40-character commit used, rather than tracking a moving branch.
