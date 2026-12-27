#!/usr/bin/env python3
"""Compare firmware .ko modules with the compiled Module.symvers.
Usage: check_modules.py Module.symvers folder_with_device_modules
Requires kmod/modprobe.
"""
import pathlib
import subprocess
import sys


def main(symvers, folder):
    built = {}
    with open(symvers, encoding="utf-8") as stream:
        for line in stream:
            fields = line.split()
            if len(fields) >= 2:
                built[fields[1]] = int(fields[0], 16)

    modules = sorted(pathlib.Path(folder).rglob("*.ko"))
    if not modules:
        sys.exit("No .ko files found")

    bad = 0
    for module in modules:
        result = subprocess.run(["modprobe", "--dump-modversions", str(module)], capture_output=True, text=True, check=True)
        rows = [line.split() for line in result.stdout.splitlines()]
        if not rows:
            print(f"NO DATA {module.name}")
            bad += 1
            continue
        missing = [symbol for _, symbol in rows if symbol not in built]
        different = [symbol for crc, symbol in rows if symbol in built and built[symbol] != int(crc, 16)]
        if missing or different:
            bad += 1
            print(f"FAIL {module.name}: missing={len(missing)} crc_mismatch={len(different)} {(different + missing)[:5]}")

    print(f"{len(modules)} modules, {bad} with problems")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
