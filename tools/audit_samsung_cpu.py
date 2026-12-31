#!/usr/bin/env python3
"""Read-only inventory of Samsung CPU frequency, scheduler and thermal policy."""
from __future__ import annotations
import argparse
import hashlib
from pathlib import Path
import re
import sys

PATTERNS = {
    "CPU frequency tables": re.compile(r"cpufreq_frequency_table|CPUFREQ_TABLE_END|opp-hz|opp-microvolt|operating-points-v2|cpu-supply"),
    "Samsung CPU policy / EMS": re.compile(r"exynos_cpufreq|exynos.?ems|SCHED_EMS|energy_model|em_dev_register_perf_domain|freq_qos|pm_qos_update_request|uclamp"),
    "Thermal / cooling": re.compile(r"cpufreq_cooling|CPU_FREQ_THERMAL|thermal_zone|cooling-device|exynos_acpm_tmu|exynos.?thermal|thermal_pressure"),
    "Boost / input policy": re.compile(r"input_booster|SEC_INPUT_BOOSTER|CPUFREQ_ADJUST|CPUFREQ_GOV_SCHEDUTIL|schedutil|boost_freq|boost_duration"),
}
ROOTS = (
    "arch/arm64/boot/dts",
    "drivers/cpufreq",
    "drivers/soc/samsung",
    "drivers/thermal",
    "drivers/devfreq",
    "kernel/sched",
    "include/linux",
    "include/trace/events",
)
SUFFIXES = {".c", ".h", ".dts", ".dtsi", ".mk"}
NAMES = {"Makefile", "Kconfig"}

def digest(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("source_root", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    root = args.source_root.resolve()
    if not root.is_dir():
        parser.error(f"source root does not exist: {root}")

    candidates = []
    for relative in ROOTS:
        scan_root = root / relative
        if not scan_root.is_dir():
            continue
        for path in scan_root.rglob("*"):
            if not path.is_file() or (path.suffix not in SUFFIXES and path.name not in NAMES):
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

    out = [
        "ChristyKernel — Samsung CPU / scheduler / thermal source audit",
        f"source_root={root}",
        f"candidate_files={len(candidates)}",
        "",
        "Read-only inventory: no OPP, voltage, governor, scheduler, boost or thermal",
        "policy is modified by this audit. Every Android source is audited separately.",
        "",
    ]
    for category in PATTERNS:
        rows = [(p, lines, found) for p, lines, found in candidates if category in found]
        out.append(f"===== {category.upper()} =====")
        if not rows:
            out.extend(["NO_MATCHES", ""])
            continue
        for path, lines, found in rows:
            out.append(f"-- {path.relative_to(root)} [{','.join(found)}] sha256={digest(path)}")
            indexes = [i for i, line in enumerate(lines) if PATTERNS[category].search(line)]
            emitted = set()
            for index in indexes:
                for number in range(max(0, index - 3), min(len(lines), index + 8)):
                    if number not in emitted:
                        out.append(f"{number + 1}: {lines[number]}")
                        emitted.add(number)
                out.append("...")
        out.append("")

    groups = sum(1 for category in PATTERNS
                 if any(category in found for _, _, found in candidates))
    out.append("AUDIT_STATUS=SOURCE_MATCHES_FOUND_REQUIRES_ENGINEERING_REVIEW"
               if groups >= 3 else "AUDIT_STATUS=INCOMPLETE_SOURCE_MATCHES")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text("\n".join(out) + "\n", encoding="utf-8")
    print(f"CPU source audit written: {args.output}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
