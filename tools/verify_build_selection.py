#!/usr/bin/env python3
"""Verify requested Android/profile/SUSFS/root selections against real build outputs."""
from __future__ import annotations
import argparse
import json
import pathlib
import sys

PROFILES = {
    "fpk-stock": ("0", "0"),
    "fpk-mglru": ("1", "0"),
    "fpk-performance": ("1", "1"),
}
ANDROID_SOURCE_SHA = {
    "15": "15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31",
    "16": "797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751",
    "17": "cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c",
}


def read_kv(path: pathlib.Path) -> dict[str, str]:
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            result[key] = value
    return result


def verify(dist: pathlib.Path, android: str, variant: str, susfs: str, root_engine: str) -> dict:
    source = read_kv(dist / "source.txt")
    config = set((dist / ".config").read_text(encoding="utf-8", errors="replace").splitlines())
    report = json.loads((dist / "susfs-integration-report.json").read_text(encoding="utf-8"))
    expected_mglru, expected_lz4 = PROFILES[variant]
    expected_status = "disabled" if susfs == "0" else "patches_applied"
    patches = report.get("patches")
    checks = {
        "android_source": source.get("android") == android,
        "source_archive_sha256": source.get("source_sha256") == ANDROID_SOURCE_SHA[android]
            and report.get("source_archive_sha256") == ANDROID_SOURCE_SHA[android],
        "fpk_enabled": source.get("fpk") == "1" and "CONFIG_FPK_CPU=y" in config,
        "profile_mglru_request": source.get("fpk_mglru_requested") == expected_mglru,
        "profile_mglru_metadata": source.get("fpk_mglru_enabled") == ("y" if "CONFIG_LRU_GEN_ENABLED=y" in config else "n"),
        "profile_mglru_config": expected_mglru == "0" or "CONFIG_LRU_GEN_ENABLED=y" in config,
        "profile_zram_request": source.get("fpk_zram_lz4_requested") == expected_lz4,
        "profile_zram_config": expected_lz4 == "0" or "CONFIG_ZRAM_DEF_COMP_LZ4=y" in config,
        "profile_zram_default": expected_lz4 == "0" or source.get("fpk_zram_default") == "lz4",
        "susfs_requested": source.get("susfs") == susfs and report.get("susfs_enabled") is (susfs == "1"),
        "susfs_status": source.get("susfs_status") == expected_status and report.get("status") == expected_status,
        "susfs_patch_count": isinstance(patches, list)
            and source.get("susfs_patch_count") == str(len(patches))
            and ((susfs == "0" and len(patches) == 0) or (susfs == "1" and len(patches) > 0)),
        "susfs_patch_results": isinstance(patches, list)
            and all(item.get("status") == "applied" for item in patches),
        "root_engine": root_engine == "clean" and source.get("root_engine") == "clean"
            and source.get("ksu") == "0" and "CONFIG_KSU=y" not in config,
        "christy_iso": source.get("christy_iso") == "y" and "CONFIG_CHRISTY_NAMESPACE_ISO=y" in config,
    }
    failed = [name for name, passed in checks.items() if not passed]
    if failed:
        raise ValueError("Build metadata verification failed: " + ", ".join(failed))
    return checks


def self_test() -> None:
    import tempfile
    with tempfile.TemporaryDirectory(prefix="fpk-selection-test-") as temp:
        root = pathlib.Path(temp)
        for variant, (mglru, lz4) in PROFILES.items():
            dist = root / variant
            dist.mkdir()
            source = {
                "android": "15", "source_sha256": ANDROID_SOURCE_SHA["15"],
                "fpk": "1", "fpk_mglru_requested": mglru, "fpk_mglru_enabled": "y" if mglru == "1" else "n",
                "fpk_zram_lz4_requested": lz4, "fpk_zram_default": "lz4" if lz4 == "1" else "",
                "susfs": "0", "susfs_status": "disabled", "susfs_patch_count": "0",
                "root_engine": "clean", "ksu": "0", "christy_iso": "y",
            }
            (dist / "source.txt").write_text("\n".join(f"{k}={v}" for k, v in source.items()) + "\n")
            config = ["CONFIG_FPK_CPU=y", "CONFIG_CHRISTY_NAMESPACE_ISO=y"]
            if mglru == "1":
                config.append("CONFIG_LRU_GEN_ENABLED=y")
            if lz4 == "1":
                config.append("CONFIG_ZRAM_DEF_COMP_LZ4=y")
            (dist / ".config").write_text("\n".join(config) + "\n")
            report = {
                "android": "15", "source_archive_sha256": ANDROID_SOURCE_SHA["15"],
                "susfs_enabled": False, "status": "disabled", "patches": [],
            }
            (dist / "susfs-integration-report.json").write_text(json.dumps(report))
            assert len(verify(dist, "15", variant, "0", "clean")) == 15
    print("FPK build-selection verification self-test: PASS (all profiles, Clean, SUSFS disabled)")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("dist", nargs="?", type=pathlib.Path)
    parser.add_argument("--android", choices=("15", "16", "17"))
    parser.add_argument("--variant", choices=tuple(PROFILES))
    parser.add_argument("--susfs", choices=("0", "1"))
    parser.add_argument("--root-engine", choices=("clean", "kernelsu-next", "apatch", "magisk"))
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        return 0
    if None in (args.dist, args.android, args.variant, args.susfs, args.root_engine):
        parser.error("dist, --android, --variant, --susfs and --root-engine are required")
    try:
        checks = verify(args.dist.resolve(strict=True), args.android, args.variant, args.susfs, args.root_engine)
    except (OSError, ValueError, json.JSONDecodeError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    print("FPK selected build metadata: PASS")
    for name in checks:
        print(f"  PASS {name}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
