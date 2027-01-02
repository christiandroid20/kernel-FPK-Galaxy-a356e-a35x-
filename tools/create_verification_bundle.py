#!/usr/bin/env python3
"""Create a clearly NON-FLASHABLE FPK A35 verification bundle."""
from __future__ import annotations
import argparse
import hashlib
import json
import pathlib
import subprocess
import sys
import zipfile
from datetime import datetime, timezone

REQUIRED = ("Image", ".config", "System.map", "Module.symvers",
            "s5e8835.dtb", "source.txt", "native-stack.txt", "susfs-integration-report.json", "SHA256SUMS")

def sha256(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("dist", type=pathlib.Path)
    parser.add_argument("output", type=pathlib.Path)
    parser.add_argument("--android", choices=("15", "16", "17"), required=True)
    parser.add_argument("--variant", choices=("fpk-stock", "fpk-mglru", "fpk-performance"), required=True)
    parser.add_argument("--susfs", choices=("0", "1"), required=True)
    parser.add_argument("--root-engine", choices=("clean", "kernelsu-next", "apatch", "magisk"), required=True)
    parser.add_argument("--commit", required=True)
    parser.add_argument("--run-id", required=True)
    parser.add_argument("--run-attempt", required=True)
    args = parser.parse_args()

    dist = args.dist.resolve(strict=True)
    output = args.output.resolve()
    if not dist.is_dir():
        raise SystemExit("ERROR: dist must be a directory")
    for name in REQUIRED:
        item = dist / name
        if not item.is_file() or item.stat().st_size == 0:
            raise SystemExit(f"ERROR: required build output missing/empty: {name}")

    image = (dist / "Image").read_bytes()
    if len(image) < 60 or image[56:60] != b"ARMd":
        raise SystemExit("ERROR: Image does not have the expected ARM64 Image header")

    # Verify the builder's complete per-file checksum list before packaging.
    subprocess.run(["sha256sum", "--strict", "--check", "SHA256SUMS"],
                   cwd=dist, check=True, stdout=subprocess.PIPE, text=True)

    modules = sorted(p for p in (dist / "modules").rglob("*.ko") if p.is_file())
    overlays = sorted(p for p in (dist / "dtbo").rglob("*") if p.is_file())
    if not modules:
        raise SystemExit("ERROR: no kernel modules found")
    if not overlays:
        raise SystemExit("ERROR: no DTBO files found")

    source = {}
    for line in (dist / "source.txt").read_text(encoding="utf-8").splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            source[key] = value
    config = (dist / ".config").read_text(encoding="utf-8", errors="replace")
    config_lines = set(config.splitlines())
    expected_profiles = {
        "fpk-stock": ("0", "0"),
        "fpk-mglru": ("1", "0"),
        "fpk-performance": ("1", "1"),
    }
    expected_mglru, expected_lz4 = expected_profiles[args.variant]
    fpk_config_matches = "CONFIG_FPK_CPU=y" in config_lines
    ksu_config_disabled = "CONFIG_KSU=y" not in config_lines
    native_stack = {}
    for line in (dist / "native-stack.txt").read_text(encoding="utf-8").splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            native_stack[key] = value
    mglru_enabled = "CONFIG_LRU_GEN_ENABLED=y" in config_lines
    lz4_enabled = "CONFIG_ZRAM_DEF_COMP_LZ4=y" in config_lines
    zram_default = source.get("fpk_zram_default", "")
    susfs_report = json.loads((dist / "susfs-integration-report.json").read_text(encoding="utf-8"))
    expected_susfs_status = "disabled" if args.susfs == "0" else "patches_applied"
    susfs_patches = susfs_report.get("patches")
    checks = {
        "android_source_matches": source.get("android") == args.android,
        "source_archive_sha256_matches": source.get("source_sha256") == susfs_report.get("source_archive_sha256"),
        "fpk_enabled": source.get("fpk") == "1" and fpk_config_matches,
        "variant_mglru_requested_matches": source.get("fpk_mglru_requested") == expected_mglru,
        "variant_mglru_config_matches": expected_mglru == "0" or mglru_enabled,
        "variant_zram_lz4_requested_matches": source.get("fpk_zram_lz4_requested") == expected_lz4,
        "variant_zram_lz4_config_matches": expected_lz4 == "0" or lz4_enabled,
        "variant_zram_default_matches": expected_lz4 == "0" or zram_default == "lz4",
        "kernel_su_disabled": source.get("ksu") == "0" and ksu_config_disabled,
        "source_archive_sha256_matches": source.get("source_sha256") == susfs_report.get("source_archive_sha256"),
        "susfs_selection_matches": source.get("susfs") == args.susfs and susfs_report.get("susfs_enabled") is (args.susfs == "1"),
        "susfs_status_matches": source.get("susfs_status") == expected_susfs_status and susfs_report.get("status") == expected_susfs_status,
        "susfs_patch_count_matches": isinstance(susfs_patches, list) and source.get("susfs_patch_count") == str(len(susfs_patches)) and ((args.susfs == "0" and len(susfs_patches) == 0) or (args.susfs == "1" and len(susfs_patches) > 0)),
        "susfs_patch_results_valid": isinstance(susfs_patches, list) and all(item.get("status") == "applied" for item in susfs_patches),
        "root_engine_clean": args.root_engine == "clean" and source.get("root_engine") == "clean",
        "filesystem_ext4_builtin": "CONFIG_EXT4_FS=y" in config_lines,
        "filesystem_f2fs_builtin": "CONFIG_F2FS_FS=y" in config_lines,
        "filesystem_erofs_builtin": "CONFIG_EROFS_FS=y" in config_lines,
        "mali_valhall_ddk_present": bool(native_stack.get("mali_ddk")),
        "mali_kbase_present": native_stack.get("mali_kbase") in ("y", "m"),
        "samsung_native_stack_recorded": all(key in native_stack for key in (
            "INPUT_TOUCHSCREEN_TCLMV2", "SEC_INPUT_BOOSTER",
            "SND_SOC_SAMSUNG_ABOX", "THERMAL", "GPU_THERMAL",
            "game_booster", "gpu_driver")),
        "arm64_image_header": True,
        "sha256_manifest_valid": True,
        "modules_present": len(modules) > 0,
        "dtbo_present": len(overlays) > 0,
    }
    if not all(checks.values()):
        raise SystemExit("ERROR: build metadata does not match requested Android/variant/KSU policy")

    files = []
    for path in sorted(p for p in dist.rglob("*") if p.is_file()):
        rel = path.relative_to(dist).as_posix()
        files.append({"path": rel, "size": path.stat().st_size, "sha256": sha256(path)})

    manifest = {
        "package_type": "NON_FLASHABLE_BUILD_VERIFICATION_BUNDLE",
        "installable": False,
        "flashable": False,
        "device": "Samsung Galaxy A35 5G (SM-A356E)",
        "android_source": args.android,
        "variant": args.variant,
        "fpk_enabled": True,
        "kernel_su_enabled": False,
        "root_engine": args.root_engine,
        "susfs_enabled": args.susfs == "1",
        "susfs_status": susfs_report.get("status"),
        "susfs_patch_count": len(susfs_patches) if isinstance(susfs_patches, list) else None,
        "firmware_target_note": "Build-source family only; exact installed PDA/build and boot-chain compatibility are not asserted.",
        "git_commit": args.commit,
        "github_actions_run_id": args.run_id,
        "github_actions_run_attempt": args.run_attempt,
        "created_utc": datetime.now(timezone.utc).isoformat(),
        "checks": checks,
        "counts": {"modules": len(modules), "dtbo": len(overlays), "files": len(files)},
        "files": files,
        "warning": "DIAGNOSTIC ONLY. NOT A RECOVERY INSTALLER, NOT AN ODIN PACKAGE, AND MUST NOT BE FLASHED.",
    }
    readme = """FPK A35 — BUILD VERIFICATION BUNDLE

THIS ARCHIVE IS NOT FLASHABLE.
It is not a recovery ZIP, AnyKernel package, boot.img, Odin TAR, or TAR.MD5.
Do not install or flash it.

It contains the raw kernel build outputs and a machine-readable manifest so the
build can be audited and compared. A successful build does not prove that the
kernel boots on a particular firmware or that its boot-chain components match.

Device target: Samsung Galaxy A35 5G (SM-A356E)
Android source: {android}
Variant: {variant}
SUSFS: {susfs} ({susfs_status})
Root engine: {root_engine}
Git commit: {commit}
Actions run: {run}

See manifest.json for checks, file hashes, and limitations.
""".format(android=args.android, variant=args.variant, susfs=args.susfs,
             susfs_status=susfs_report.get("status"), root_engine=args.root_engine,
             commit=args.commit, run=args.run_id)

    output.parent.mkdir(parents=True, exist_ok=True)
    root = f"FPK-A35-VERIFY-Android{args.android}-{args.variant}-run{args.run_id}"
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
        archive.writestr(f"{root}/README-NOT-FLASHABLE.txt", readme)
        archive.writestr(f"{root}/manifest.json", json.dumps(manifest, indent=2) + "\n")
        for path in sorted(p for p in dist.rglob("*") if p.is_file()):
            archive.write(path, f"{root}/artifacts/{path.relative_to(dist).as_posix()}")
    digest = sha256(output)
    output.with_suffix(output.suffix + ".sha256").write_text(
        f"{digest}  {output.name}\n", encoding="utf-8")
    print(f"Verification bundle created: {output}")
    print(f"SHA-256: {digest}")
    print("NON-FLASHABLE: diagnostic archive only.")
    return 0

if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, subprocess.CalledProcessError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        raise SystemExit(1)
