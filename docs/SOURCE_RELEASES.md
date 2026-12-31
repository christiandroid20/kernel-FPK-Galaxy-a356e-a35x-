# Samsung source ZIP assets for FPK A35

The workflow expects one GitHub Release in this repository with the exact tag:

`samsung-sources`

Upload the official Samsung source archives as **Release assets** (not Git commits), using these exact filenames:

| Android | Required asset filename | Expected SHA-256 |
|---|---|---|
| 15 | `SM-A356E_15_Opensource.zip` | `15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31` |
| 16 | `SM-A356E_16_Opensource.zip` | `797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751` |
| 17 | `SM-A356E_17_Opensource.zip` | `cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c` |

## One-time setup

1. Open the repository on GitHub.
2. Go to **Releases** and create a release with tag `samsung-sources`.
3. Attach all three ZIPs as binary assets, preserving the exact filenames above.
4. Publish the release.

Do not commit the ZIPs into the repository. Each archive is hundreds of megabytes; Release assets keep them out of Git history.

## Automatic workflow behavior

Open **Actions → FPK A35 kernel builder → Run workflow**.

- Select `15`, `16`, or `17` to build one source.
- Select `all` to run all three builds sequentially.
- Select `stock` first to establish a clean Samsung baseline.
- Select `custom` only after the stock build has succeeded and the FPK integration has been reviewed.

The workflow constructs the Release download URL automatically. It downloads the selected asset, then `build.sh` checks its SHA-256 against the allowlist before extraction. A missing asset or mismatched checksum stops the build.

Artifacts are diagnostic build outputs, not flashable packages. A successful compile alone does not prove the kernel boots on the SM-A356E.
