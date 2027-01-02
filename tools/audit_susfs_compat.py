#!/usr/bin/env python3
"""Audit Samsung 5.15 source compatibility before any SUSFS port is attempted.

This tool is deliberately read-only: it records the exact kernel tree/API surface
and refuses an unexpected base. It does not copy SUSFS code or claim integration.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

EXPECTED = {
    "15": "5.15.153",
    "16": "5.15.180",
    "17": "5.15.197",
}
FILES = (
    "fs/open.c",
    "fs/namespace.c",
    "fs/namei.c",
    "fs/proc/base.c",
    "fs/proc/cmdline.c",
    "fs/proc/task_mmu.c",
    "include/linux/fs.h",
    "include/linux/mount.h",
    "include/linux/namei.h",
    "include/linux/proc_fs.h",
)
SYMBOLS = (
    "susfs_is_current_non_root_user_app_proc",
    "security_inode_getattr",
    "security_inode_permission",
    "security_sb_mount",
    "path_get",
    "d_path",
    "proc_pid_status",
    "proc_pid_cmdline",
    "show_map_vma",
    "copy_mount_options",
    "do_filp_open",
    "getname_flags",
)


def kernel_version(root: Path) -> str:
    makefile = (root / "Makefile").read_text(encoding="utf-8", errors="replace")
    values = {}
    for key in ("VERSION", "PATCHLEVEL", "SUBLEVEL"):
        match = re.search(rf"(?m)^{key}\\s*=\\s*(\\d+)", makefile)
        if not match:
            raise ValueError(f"cannot determine {key} from kernel Makefile")
        values[key] = match.group(1)
    return ".".join(values[key] for key in ("VERSION", "PATCHLEVEL", "SUBLEVEL"))


def digest(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def inspect(root: Path, android: str) -> dict:
    version = kernel_version(root)
    expected = EXPECTED[android]
    if version != expected:
        raise ValueError(
            f"Android {android} source mismatch: expected {expected}, found {version}"
        )
    files = {}
    missing = []
    for rel in FILES:
        path = root / rel
        if path.is_file():
            files[rel] = digest(path)
        else:
            missing.append(rel)

    hits = {symbol: [] for symbol in SYMBOLS}
    for rel in FILES:
        path = root / rel
        if not path.is_file():
            continue
        data = path.read_text(encoding="utf-8", errors="replace")
        for symbol in SYMBOLS:
            if symbol in data:
                hits[symbol].append(rel)

    return {
        "android_source": android,
        "kernel_version": version,
        "expected_kernel_version": expected,
        "source_files_sha256": files,
        "missing_source_files": missing,
        "symbol_locations": hits,
        "christy_iso_hook_candidate": bool(
            hits["susfs_is_current_non_root_user_app_proc"]
        ),
        "susfs_status": "not_integrated",
        "integration_note": (
            "Read-only compatibility inventory only. No SUSFS files or patches "
            "were applied; a Samsung-specific port must be reviewed and tested."
        ),
    }


def self_test() -> None:
    import tempfile

    with tempfile.TemporaryDirectory(prefix="fpk-susfs-audit-") as temp:
        root = Path(temp)
        (root / "fs/proc").mkdir(parents=True)
        (root / "include/linux").mkdir(parents=True)
        (root / "Makefile").write_text(
            "VERSION = 5\nPATCHLEVEL = 15\nSUBLEVEL = 153\n",
            encoding="utf-8",
        )
        for rel in FILES:
            path = root / rel
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text("", encoding="utf-8")
        (root / "fs/proc/base.c").write_text(
            "bool susfs_is_current_non_root_user_app_proc(void);\n",
            encoding="utf-8",
        )
        result = inspect(root, "15")
        assert result["kernel_version"] == "5.15.153"
        assert result["christy_iso_hook_candidate"] is True
        assert result["susfs_status"] == "not_integrated"
        try:
            inspect(root, "16")
        except ValueError:
            pass
        else:
            raise AssertionError("Android 16 must reject an Android 15 source tree")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("source", nargs="?", type=Path)
    parser.add_argument("--android", choices=EXPECTED)
    parser.add_argument("--output", type=Path)
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        self_test()
        print("SUSFS source audit self-test: PASS")
        return 0
    if args.source is None or args.android is None or args.output is None:
        parser.error("source, --android and --output are required")
    try:
        report = inspect(args.source.resolve(), args.android)
    except (OSError, ValueError) as exc:
        print(f"ERROR: SUSFS source audit: {exc}", file=sys.stderr)
        return 1
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    print(
        f"SUSFS audit inventory: Android {args.android}, "
        f"kernel {report['kernel_version']}; no patch applied."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
