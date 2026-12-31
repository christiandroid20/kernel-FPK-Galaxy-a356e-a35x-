#!/usr/bin/env python3
"""Read-only inventory of Samsung block, filesystem, reclaim and ZRAM source."""
from __future__ import annotations
import argparse
import hashlib
from pathlib import Path
import re
import sys

PATTERNS = {
    "Block layer / blk-mq": re.compile(r"blk_mq|blk-mq|queue_rq|mq_ops|elevator|iosched|nr_requests|read_ahead_kb"),
    "I/O schedulers": re.compile(r"CONFIG_MQ_IOSCHED|CONFIG_IOSCHED_BFQ|CONFIG_IOSCHED_KYBER|bfq|kyber|mq-deadline|none"),
    "F2FS / EROFS": re.compile(r"f2fs|erofs|compression|compress_algorithm|gc_merge|background_gc|z_erofs"),
    "Memory reclaim / MGLRU": re.compile(r"LRU_GEN|lru_gen|vmscan|shrink_node|reclaim|watermark_scale_factor|watermark_boost_factor"),
    "ZRAM / swap": re.compile(r"CONFIG_ZRAM|zram_drv|comp_algorithm|CONFIG_ZSMALLOC|zswap|frontswap"),
}
ROOTS = ("block", "drivers/block", "drivers/md", "fs/f2fs", "fs/erofs",
         "mm", "include/linux", "init", "drivers/staging")
SUFFIXES = {".c", ".h", ".dts", ".dtsi", ".mk"}
NAMES = {"Makefile", "Kconfig"}

def digest(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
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
    candidates = []
    for relative in ROOTS:
        base = root / relative
        if not base.is_dir():
            continue
        for path in base.rglob("*"):
            if not path.is_file() or (path.suffix not in SUFFIXES and path.name not in NAMES):
                continue
            try:
                if path.stat().st_size > 8 * 1024 * 1024:
                    continue
                lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
            except OSError:
                continue
            found = [name for name, pattern in PATTERNS.items()
                     if any(pattern.search(line) for line in lines)]
            if found:
                candidates.append((path, lines, found))
    out = [
        "ChristyKernel — Samsung block / filesystem / memory-I/O source audit",
        f"source_root={root}",
        f"candidate_files={len(candidates)}",
        "",
        "Read-only inventory. No scheduler, queue, filesystem, reclaim or ZRAM",
        "runtime setting is changed. Review every Android source independently.",
        "",
    ]
    for category, pattern in PATTERNS.items():
        rows = [(p, lines, found) for p, lines, found in candidates if category in found]
        out.append(f"===== {category.upper()} =====")
        if not rows:
            out.extend(["NO_MATCHES", ""])
            continue
        for path, lines, found in rows:
            out.append(f"-- {path.relative_to(root)} [{','.join(found)}] sha256={digest(path)}")
            indexes = [i for i, line in enumerate(lines) if pattern.search(line)]
            emitted = set()
            for index in indexes:
                for n in range(max(0, index - 2), min(len(lines), index + 6)):
                    if n not in emitted:
                        out.append(f"{n + 1}: {lines[n]}")
                        emitted.add(n)
                out.append("...")
        out.append("")
    groups = sum(any(category in found for _, _, found in candidates) for category in PATTERNS)
    out.append("AUDIT_STATUS=SOURCE_MATCHES_FOUND_REQUIRES_ENGINEERING_REVIEW"
               if groups >= 3 else "AUDIT_STATUS=INCOMPLETE_SOURCE_MATCHES")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text("\n".join(out) + "\n", encoding="utf-8")
    print(f"I/O source audit written: {args.output}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
