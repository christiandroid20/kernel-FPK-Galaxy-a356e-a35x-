#!/usr/bin/env python3
"""Synthetic layout test for the Samsung source integration script."""
from pathlib import Path
import shutil
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory(prefix="christy-iso-test-") as temp:
    work = Path(temp)
    fake_repo = work / "repo"
    kernel = work / "kernel"
    shutil.copytree(repo / "kernel" / "christy_iso",
                    fake_repo / "kernel" / "christy_iso")
    (fake_repo / "tools").mkdir()
    shutil.copy2(repo / "tools" / "integrate_christy_iso.py",
                 fake_repo / "tools" / "integrate_christy_iso.py")

    fixtures = {
        "security/Kconfig": 'menu "Security options"\nendmenu\n',
        "security/Makefile": "# security objects\n",
        "kernel/sys.c": (
            "/* SPDX-License-Identifier: GPL-2.0 */\n"
            "#include <linux/prctl.h>\n"
            "SYSCALL_DEFINE5(prctl, int, option, unsigned long, arg2, "
            "unsigned long, arg3, unsigned long, arg4, unsigned long, arg5)\n"
            "{\n\tswitch (option) {\n\tdefault:\n\t\tbreak;\n\t}\n}\n"
        ),
        "include/uapi/linux/prctl.h": "/* SPDX-License-Identifier: GPL-2.0 */\n",
    }
    for rel, data in fixtures.items():
        path = kernel / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(data, encoding="utf-8")

    command = ["python3", str(fake_repo / "tools" / "integrate_christy_iso.py"),
               str(kernel)]
    subprocess.run(command, check=True)
    subprocess.run(command, check=True)

    sysc = (kernel / "kernel" / "sys.c").read_text(encoding="utf-8")
    assert sysc.count("#include <linux/christy_iso.h>") == 1
    assert sysc.count("case PR_CHRISTY_ISO:") == 1
    assert (kernel / "security" / "christy_iso" / "christy_iso.c").is_file()
    assert (kernel / "include" / "linux" / "christy_iso.h").is_file()
    assert (kernel / "include" / "uapi" / "linux" / "prctl.h").read_text(
        encoding="utf-8").count("#define PR_CHRISTY_ISO 0x43524953") == 1
    assert (kernel / "security" / "Kconfig").read_text(
        encoding="utf-8").count('source "security/christy_iso/Kconfig"') == 1
    assert (kernel / "security" / "Makefile").read_text(
        encoding="utf-8").count("obj-$(CONFIG_CHRISTY_NAMESPACE_ISO) += christy_iso/") == 1

# Verify the source API is safe when CONFIG_CHRISTY_NAMESPACE_ISO is disabled.
for header in (
    repo / "kernel" / "christy_iso" / "include" / "linux" / "christy_iso.h",
    repo / "kernel" / "christy_iso" / "christy_iso.h",
):
    data = header.read_text(encoding="utf-8")
    assert "#ifdef CONFIG_CHRISTY_NAMESPACE_ISO" in data
    assert "static inline bool christy_iso_is_authorized_uid(void)" in data
    assert "return false;" in data
    assert "static inline long christy_iso_prctl" in data
    assert "return -EINVAL;" in data

core = (repo / "kernel" / "christy_iso" / "christy_iso.c").read_text(
    encoding="utf-8")
assert "EXPORT_SYMBOL_GPL(christy_iso_is_authorized_uid);" in core
assert "if (!christy_iso_is_authorized_uid())" in core
assert core.index("if (!christy_iso_is_authorized_uid())") < core.index(
    "if (command == CHRISTY_ISO_CHECK)")
assert "christy_iso_diag" not in core
assert "christy_iso_checks" not in core
assert "christy_iso_denials" not in core
assert "proc_create(" not in core

print("Christy ISO synthetic integration test: PASS")
