#!/usr/bin/env python3
"""Integrate the repository-owned Christy ISO core into an extracted Samsung kernel."""
from pathlib import Path
import re
import shutil
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: integrate_christy_iso.py <extracted-kernel-source>")
root = Path(sys.argv[1]).resolve()
repo = Path(__file__).resolve().parents[1]
source = repo / "kernel" / "christy_iso"

required = [
    root / "security" / "Kconfig",
    root / "security" / "Makefile",
    root / "kernel" / "sys.c",
    root / "include" / "uapi" / "linux" / "prctl.h",
]
missing = [str(p) for p in required if not p.is_file()]
if missing:
    raise SystemExit("ERROR: Samsung kernel layout incomplete: " + ", ".join(missing))

target = root / "security" / "christy_iso"
target.mkdir(parents=True, exist_ok=True)
for name in ("Kconfig", "Makefile", "christy_iso.c", "christy_iso.h"):
    shutil.copy2(source / name, target / name)

public_header = source / "include" / "linux" / "christy_iso.h"
include_target = root / "include" / "linux" / "christy_iso.h"
include_target.parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(public_header, include_target)

def ensure_line(path: Path, line: str, *, before_endmenu: bool = False) -> None:
    text = path.read_text(encoding="utf-8")
    count = sum(1 for item in text.splitlines() if item.strip() == line)
    if count > 1:
        raise SystemExit(f"ERROR: duplicate integration line in {path}: {line}")
    if count == 1:
        return
    if before_endmenu:
        matches = list(re.finditer(r"(?m)^endmenu\\s*$", text))
        if not matches:
            raise SystemExit(f"ERROR: no endmenu found in {path}")
        pos = matches[-1].start()
        text = text[:pos] + line + "\\n" + text[pos:]
    else:
        text = text.rstrip() + "\\n" + line + "\\n"
    path.write_text(text, encoding="utf-8")

ensure_line(root / "security" / "Kconfig", 'source "security/christy_iso/Kconfig"')
ensure_line(root / "security" / "Makefile",
            "obj-$(CONFIG_CHRISTY_NAMESPACE_ISO) += christy_iso/")

prctl = root / "include" / "uapi" / "linux" / "prctl.h"
text = prctl.read_text(encoding="utf-8")
define = "#define PR_CHRISTY_ISO 0x43524953"
if define not in text:
    text = text.rstrip() + "\\n\\n/* Christy Kernel Manager restricted interface. */\\n" + define + "\\n"
    prctl.write_text(text, encoding="utf-8")

sysc = root / "kernel" / "sys.c"
text = sysc.read_text(encoding="utf-8")
include = '#include <linux/christy_iso.h>'
if include not in text:
    text = include + "\\n" + text
marker = "case PR_CHRISTY_ISO:"
if marker not in text:
    start = text.find("SYSCALL_DEFINE5(prctl")
    if start < 0:
        raise SystemExit("ERROR: SYSCALL_DEFINE5(prctl) not found")
    default = re.search(r"(?m)^\\s*default\\s*:", text[start:])
    if not default:
        raise SystemExit("ERROR: prctl switch default case not found; refusing unsafe edit")
    pos = start + default.start()
    case = ("\\tcase PR_CHRISTY_ISO:\\n"
            "\\t\\terror = christy_iso_prctl(arg2, arg3);\\n"
            "\\t\\tbreak;\\n")
    text = text[:pos] + case + text[pos:]
    sysc.write_text(text, encoding="utf-8")

print("Christy ISO integration applied: security/Kconfig, security/Makefile, "
      "include/uapi/linux/prctl.h, kernel/sys.c")
