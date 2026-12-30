# Step 2 decompression safety review

Review date: 2026-12-29  
Branch: `fpk-recovery-step3-audit`

## Finding

The previous Step 2 implementation decompressed each top-level `.lz4` member directly to a scratch file using `subprocess.run`, then checked the aggregate decompressed byte count only after decompression had completed. The aggregate setting therefore did not prevent an individual member from consuming scratch storage beyond the configured budget before the check.

## Change

The analyzer now streams LZ4 output from stdout into the scratch file and checks the remaining aggregate budget before writing each 1 MiB block. It also:
- Applies a 900-second process timeout.
- Removes partial output when decompression fails or exceeds the remaining budget.
- Stops scanning further LZ4 members when the aggregate budget is exhausted.
- Rejects non-positive, infinite, or NaN values for `--max-decompressed-gib`.
- Keeps the existing read-only behavior: no firmware binaries or scripts are executed, and archive paths are not extracted as filesystem paths.

## Validation status

The GitHub Actions workflow `FPK Recovery Analyzer` is the authoritative automated validation path. It compiles all Python analyzers, runs the Step 3 parser self-tests, and performs the full archive analysis against the configured SHA-256-pinned `Resources.zip`.

A source change is not considered validated merely because it was committed. Record the corresponding Actions run and conclusion here after it completes.

## Scope

This change limits decompressed scratch output. It does not prove that all archive parsing paths are immune to every malformed-input or resource-exhaustion case, and it does not add Vendor ELF extraction. The missing original firmware payload remains necessary for that next phase.
