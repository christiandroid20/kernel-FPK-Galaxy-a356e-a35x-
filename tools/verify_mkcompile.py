#!/usr/bin/env python3
"""Validate Samsung's mkcompile_h timestamp handling without modifying source."""
from __future__ import annotations

import pathlib
import sys

EXPECTED_LINE = 'UTS_VERSION="$(echo $UTS_VERSION $CONFIG_FLAGS $TIMESTAMP | cut -b -$UTS_LEN)"'
SAMPLE_VERSION = "#1 SMP PREEMPT Sun Dec 27 14:17:00 CST 2026"


def validate_text(text: str) -> None:
    count = sum(1 for line in text.splitlines() if line.strip() == EXPECTED_LINE)
    if count != 1:
        raise ValueError(
            "scripts/mkcompile_h must contain exactly one audited UTS_VERSION "
            f"timestamp line; found {count}."
        )
    if "ChristyKernel" in text:
        raise ValueError(
            "scripts/mkcompile_h contains a custom ChristyKernel marker; "
            "the project identity belongs in LOCALVERSION, not uname -v."
        )
    try:
        encoded = SAMPLE_VERSION.encode("ascii")
    except UnicodeEncodeError as exc:
        raise ValueError("The UTS_VERSION sample must be ASCII.") from exc
    if len(encoded) > 64:
        raise ValueError(
            f"The uname -v sample exceeds Linux UTS_LEN=64 ({len(encoded)} bytes)."
        )


def self_test() -> None:
    fixture = "#!/bin/sh\n" + EXPECTED_LINE + "\n"
    validate_text(fixture)
    for bad in ("", fixture + EXPECTED_LINE + "\n",
                fixture + "# ChristyKernel\n"):
        try:
            validate_text(bad)
        except ValueError:
            continue
        raise AssertionError("A malformed mkcompile_h fixture passed validation.")
    print("mkcompile_h verifier self-test: OK")


def main(argv: list[str]) -> int:
    if argv == ["--self-test"]:
        self_test()
        return 0
    if len(argv) != 1:
        print(f"Usage: {pathlib.Path(sys.argv[0]).name} <scripts/mkcompile_h> | --self-test",
              file=sys.stderr)
        return 2
    path = pathlib.Path(argv[0])
    if not path.is_file():
        print(f"ERROR: missing mkcompile_h: {path}", file=sys.stderr)
        return 1
    try:
        validate_text(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, ValueError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    print("mkcompile_h verified; Samsung timestamp generation is left unchanged.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
