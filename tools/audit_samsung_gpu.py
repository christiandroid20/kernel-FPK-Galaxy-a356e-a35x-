#!/usr/bin/env python3
"""Read-only audit of the exact Samsung source used for a ChristyKernel build."""
from __future__ import annotations
import argparse
import hashlib
from pathlib import Path
import re
import sys

PATTERNS = {
    "GPU device-tree": re.compile(r"mali@|gpu_dvfs_table|gpu_max_clock|gpu_min_clock|gpu_dvfs_polling_time|interactive_info"),
    "Mali DDK / kbase": re.compile(r"MALI_RELEASE_NAME|MALI_DDK|CONFIG_MALI_|mali_kbase|kbase"),
    "Exynos GPU DVFS": re.compile(r"gpu_dvfs_governor|gpex_dvfs|gpexbe_clock|highspeed_clock|highspeed_load|cal_dfs_get_rate_asv_table"),
}
TEXT_SUFFIXES = {".c", ".h", ".dts", ".dtsi", ".mk"}
TEXT_NAMES = {"Makefile", "Kconfig"}

def digest(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("source_root", type=Path)
    ap.add_argument("output", type=Path)
    args = ap.parse_args()
    root = args.source_root.resolve()
    if not root.is_dir():
        ap.error(f"source root does not exist: {root}")

    gpu_root = root / "drivers/gpu/arm"
    candidates = []
    scan_roots = [root / "arch/arm64/boot/dts", gpu_root]
    for scan_root in scan_roots:
        if not scan_root.is_dir():
            continue
        for path in scan_root.rglob("*"):
            if not path.is_file() or (path.suffix not in TEXT_SUFFIXES and path.name not in TEXT_NAMES):
                continue
            try:
                if path.stat().st_size > 8 * 1024 * 1024:
                    continue
                data = path.read_text(encoding="utf-8", errors="replace")
            except OSError:
                continue
            found = [name for name, pattern in PATTERNS.items() if pattern.search(data)]
            if found:
                candidates.append((path, data.splitlines(), found))

    dts_hits = [(p, lines, found) for p, lines, found in candidates
                if "GPU device-tree" in found and (p.suffix in {".dts", ".dtsi"})]
    mali_hits = [(p, lines, found) for p, lines, found in candidates
                 if any(x in found for x in ("Mali DDK / kbase", "Exynos GPU DVFS"))]

    out = [
        "ChristyKernel — Samsung Mali / Exynos GPU source audit",
        f"source_root={root}",
        f"drivers_gpu_arm_exists={str(gpu_root.is_dir()).lower()}",
        f"candidate_files={len(candidates)}",
        "",
        "This is a read-only inventory. It does not patch clocks, OPPs, voltages,",
        "governors, firmware, kbase, or thermal limits.",
        "",
    ]
    for title, rows in (("DEVICE TREE", dts_hits), ("MALI DDK / EXYNOS DVFS", mali_hits)):
        out.append(f"===== {title} =====")
        if not rows:
            out.append("NO_MATCHES")
            out.append("")
            continue
        for path, lines, found in rows:
            rel = path.relative_to(root)
            out.append(f"-- {rel} [{','.join(found)}] sha256={digest(path)}")
            indexes = [i for i, line in enumerate(lines)
                       if any(PATTERNS[name].search(line) for name in found)]
            emitted = set()
            for idx in indexes:
                lo, hi = max(0, idx - 3), min(len(lines), idx + 8)
                for n in range(lo, hi):
                    if n not in emitted:
                        out.append(f"{n + 1}: {lines[n]}")
                        emitted.add(n)
                out.append("...")
        out.append("")

    if not dts_hits:
        out.append("AUDIT_STATUS=INCOMPLETE_NO_GPU_DTS_MATCH")
    elif not mali_hits:
        out.append("AUDIT_STATUS=INCOMPLETE_NO_MALI_DRIVER_MATCH")
    else:
        out.append("AUDIT_STATUS=SOURCE_MATCHES_FOUND_REQUIRES_ENGINEERING_REVIEW")

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text("\n".join(out) + "\n", encoding="utf-8")
    print(f"GPU source audit written: {args.output}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
