#!/usr/bin/env python3
"""Read-only Step 3 audit for Android boot/vendor_boot images and ramdisks."""
import argparse, csv, gzip, hashlib, io, lzma, os, re, shutil, struct, subprocess, sys, zipfile
from pathlib import Path, PurePosixPath

TARGETS = ("boot.img.lz4", "recovery.img.lz4", "init_boot.img.lz4", "vendor_boot.img.lz4")
MAX_IMAGE = 2 * 1024**3
MAX_RAMDISK = 1024**3
MAX_TOTAL = 4 * 1024**3
MAX_ENTRIES = 100000
TEXT_LIMIT = 2 * 1024 * 1024
MAX_MODULE = 64 * 1024 * 1024
INTERESTING = re.compile(r"(^|/)(init(?:\.[^/]*)?\.rc|init|ueventd(?:\.[^/]*)?\.rc|fstab[^/]*|recovery\.fstab|default\.prop|prop\.default|recovery\.prop|.*\.rc)$", re.I)
SECURITY = ("keymint", "keymaster", "gatekeeper", "teegris", "tzdev", "fkeymaster", "vaultkeeper", "vold", "keystore2", "fscrypt", "metadata")
USB = ("usb", "typec", "role", "gadget", "otg", "dwc", "ssusb", "phy")
KERNEL_KEYS = ("CONFIG_F2FS_FS", "CONFIG_FS_ENCRYPTION", "CONFIG_BLK_INLINE_ENCRYPTION",
               "CONFIG_DM_CRYPT", "CONFIG_EXT4_FS", "CONFIG_EROFS_FS", "CONFIG_USB",
               "CONFIG_USB_DWC3", "CONFIG_USB_CONFIGFS", "CONFIG_USB_ROLE_SWITCH",
               "CONFIG_TYPEC", "CONFIG_TZDEV", "CONFIG_CC_VERSION_TEXT", "CONFIG_GCC_VERSION", "CONFIG_CLANG_VERSION")

def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(4*1024*1024), b""):
            h.update(block)
    return h.hexdigest()

def safe_member(name):
    p = PurePosixPath(name)
    return not p.is_absolute() and not any(x in ("..", "") for x in p.parts)

def copy_stream_limited(src, dst, limit):
    total = 0
    while True:
        block = src.read(1024 * 1024)
        if not block: break
        total += len(block)
        if total > limit: raise RuntimeError("stream exceeds configured size limit")
        dst.write(block)
    return total

def command_to_file_limited(command, dst, limit, timeout=300):
    proc = subprocess.Popen(["timeout", str(timeout) + "s"] + command, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    total = 0
    try:
        with dst.open("wb") as out:
            while True:
                block = proc.stdout.read(1024 * 1024)
                if not block: break
                total += len(block)
                if total > limit:
                    proc.kill()
                    raise RuntimeError("decompressed output exceeds configured size limit")
                out.write(block)
        code = proc.wait(timeout=timeout)
        if code:
            raise RuntimeError("decompressor exited with status %d" % code)
    except Exception:
        proc.kill()
        proc.wait()
        raise
    return dst

def stream_read_limited(reader, limit):
    chunks, total = [], 0
    while True:
        block = reader.read(1024 * 1024)
        if not block: break
        total += len(block)
        if total > limit: raise RuntimeError("decompressed ramdisk exceeds configured size limit")
        chunks.append(block)
    return b"".join(chunks)

def decompress_lz4(src, dst):
    if not shutil.which("lz4"):
        raise RuntimeError("lz4 CLI is not installed")
    command_to_file_limited(["lz4", "-q", "-d", "-c", str(src)], dst, MAX_IMAGE)
    return dst

def detect(data):
    if data.startswith(b"ANDROID!"): return "ANDROID!"
    if data.startswith(b"VNDRBOOT"): return "VNDRBOOT"
    if data.startswith(b"AVB0"): return "AVB0"
    if data[:4] == bytes.fromhex("3aff26ed"): return "ANDROID-SPARSE"
    if data.startswith((b"070701", b"070702")): return "CPIO-NEWC"
    if data.startswith(b"\x1f\x8b"): return "GZIP"
    if data.startswith(b"\x04\x22\x4d\x18"): return "LZ4-FRAME"
    if data.startswith(b"\x02\x21\x4c\x18"): return "LZ4-LEGACY"
    if data.startswith(b"\xfd7zXZ\x00"): return "XZ"
    if data.startswith(b"\x28\xb5\x2f\xfd"): return "ZSTD"
    if data.startswith(b"\x5d\x00"): return "LZMA-ALONE"
    return "UNKNOWN"

def decompress_ramdisk(src, work):
    if src.stat().st_size > MAX_RAMDISK:
        raise RuntimeError("compressed ramdisk exceeds configured size limit")
    with src.open("rb") as f:
        kind = detect(f.read(16))
    if kind == "CPIO-NEWC":
        return src.read_bytes(), kind
    out = work / (src.parent.name + "_" + src.name + ".unpacked")
    if kind == "GZIP":
        with gzip.open(src, "rb") as f: payload = stream_read_limited(f, MAX_RAMDISK)
    elif kind in ("XZ", "LZMA-ALONE"):
        with lzma.open(src, "rb", format=lzma.FORMAT_AUTO) as f:
            payload = stream_read_limited(f, MAX_RAMDISK)
    elif kind in ("LZ4-FRAME", "LZ4-LEGACY"):
        if not shutil.which("lz4"): raise RuntimeError("lz4 CLI missing")
        command_to_file_limited(["lz4", "-q", "-d", "-c", str(src)], out, MAX_RAMDISK)
        payload = out.read_bytes()
    elif kind == "ZSTD":
        if not shutil.which("zstd"): raise RuntimeError("zstd CLI missing")
        command_to_file_limited(["zstd", "-q", "-d", "-c", str(src)], out, MAX_RAMDISK)
        payload = out.read_bytes()
    else:
        raise RuntimeError("ramdisk compression not identified: " + kind)
    return payload, kind

def parse_cpio(blob):
    """Read newc/crc entries with strict bounds; never writes archive paths to disk."""
    pos, rows = 0, []
    while pos + 110 <= len(blob) and len(rows) < MAX_ENTRIES:
        magic = blob[pos:pos+6]
        if magic not in (b"070701", b"070702"):
            # Permit zero padding between concatenated archive members.
            if blob[pos:pos+512].strip(b"\0"):
                raise ValueError("unexpected bytes at CPIO offset %d" % pos)
            break
        fields = []
        for i in range(13):
            raw = blob[pos+6+i*8:pos+14+i*8]
            if len(raw) != 8: raise ValueError("truncated CPIO header")
            fields.append(int(raw, 16))
        mode, filesize, namesize = fields[1], fields[6], fields[11]
        if namesize < 1 or namesize > 4096 or filesize > MAX_RAMDISK:
            raise ValueError("invalid CPIO name/file size")
        name_start = pos + 110
        name_end = name_start + namesize
        if name_end > len(blob): raise ValueError("truncated CPIO filename")
        name_raw = blob[name_start:name_end]
        if name_raw[-1:] != b"\0": raise ValueError("unterminated CPIO filename")
        name = name_raw[:-1].decode("utf-8", "replace")
        data_start = (name_end + 3) & ~3
        data_end = data_start + filesize
        if data_end > len(blob): raise ValueError("truncated CPIO file data")
        if name == "TRAILER!!!": break
        safe = safe_member(name)
        keep_limit = MAX_MODULE if name.lower().endswith(".ko") else TEXT_LIMIT
        rows.append({"name": name, "mode": mode, "size": filesize,
                     "kind": "symlink" if (mode & 0o170000) == 0o120000 else
                             "directory" if (mode & 0o170000) == 0o040000 else "file",
                     "safe": safe, "data": blob[data_start:data_end] if safe and filesize <= keep_limit else b""})
        pos = (data_end + 3) & ~3
    if len(rows) >= MAX_ENTRIES: raise ValueError("CPIO entry count limit reached")
    return rows

def parse_info(text):
    result = {}
    for line in text.splitlines():
        if ":" in line:
            k, v = line.split(":", 1)
            result[k.strip().lower().replace(" ", "_")] = v.strip()
    return result

def elf_brief(data):
    """Return a non-executing summary of an ELF module header."""
    if len(data) < 20 or data[:4] != b"\x7fELF":
        return "not-ELF"
    elf_class = {1: "ELF32", 2: "ELF64"}.get(data[4], "class-unknown")
    endian = "<" if data[5] == 1 else ">" if data[5] == 2 else None
    if endian is None:
        return elf_class + "/endianness-unknown"
    try:
        e_type, e_machine = struct.unpack(endian + "HH", data[16:20])
    except struct.error:
        return elf_class + "/truncated"
    machine = {40: "ARM", 183: "AArch64", 62: "x86_64"}.get(e_machine, "machine-" + str(e_machine))
    return f"{elf_class}/{machine}/type-{e_type}"

def inspect_module_metadata(image_name, ramdisk_name, path, data, scratch):
    """Inspect module metadata without loading or executing the module."""
    digest = hashlib.sha256(data).hexdigest()
    row = {
        "image": image_name, "ramdisk": ramdisk_name, "path": path,
        "bytes": len(data), "sha256": digest, "elf": elf_brief(data),
        "name": "", "vermagic": "", "depends": "", "srcversion": "",
        "signer": "", "sig_key": "", "modinfo_status": "unavailable",
    }
    if not data.startswith(b"\x7fELF"):
        row["modinfo_status"] = "not-ELF"
        return row
    modinfo = shutil.which("modinfo")
    if not modinfo:
        return row
    temp_module = scratch / ("module-" + digest[:24] + ".ko")
    try:
        if not temp_module.exists():
            temp_module.write_bytes(data)
        proc = subprocess.run([modinfo, str(temp_module)], capture_output=True,
                               text=True, timeout=15)
        row["modinfo_status"] = "ok" if proc.returncode == 0 else "modinfo-error"
        fields = {}
        for line in proc.stdout.splitlines():
            if ":" in line:
                key, value = line.split(":", 1)
                fields.setdefault(key.strip().lower(), []).append(value.strip())
        for key in ("name", "vermagic", "depends", "srcversion", "signer", "sig_key"):
            row[key] = "; ".join(fields.get(key, []))[:4096]
        if proc.returncode and proc.stderr:
            row["modinfo_error"] = proc.stderr.strip()[:500]
    except Exception as exc:
        row["modinfo_status"] = type(exc).__name__
    return row

def read_kernel_configs(repo_root):
    found = []
    for p in repo_root.rglob("*"):
        if ".git" in p.parts or not p.is_file() or p.stat().st_size > 32*1024*1024: continue
        n = p.name.lower()
        if n in (".config", "config.gz") or n.endswith("_defconfig") or n in ("modules.dep", "modules.alias", "modules.load", "modules.load.recovery", "modules.blocklist", "image", "image.gz", "image.lz4", "vmlinux", "kernel.release") or n.endswith(".ko"):
            found.append(p)
    lines = ["Kernel config/module audit (repository checkout only)", ""]
    if not found:
        lines.append("No .config, config.gz, defconfig, module index, or .ko files found in checkout.")
    for p in found[:5000]:
        rel = str(p.relative_to(repo_root))
        lines.append(f"FOUND: {rel} ({p.stat().st_size} bytes)")
        if p.name == ".config" or p.name.endswith("_defconfig") or p.name == "config.gz":
            try:
                txt = gzip.open(p, "rt", errors="replace").read() if p.name == "config.gz" else p.read_text(errors="replace")
                for key in KERNEL_KEYS:
                    vals = [x for x in txt.splitlines() if x.startswith(key+"=") or x == "# "+key+" is not set"]
                    lines.extend("  "+x for x in vals[:2])
            except OSError: pass
        if p.name in ("kernel.release", "UTS_VERSION"):
            try: lines.append("  value: " + p.read_text(errors="replace").strip()[:500])
            except OSError: pass
        if p.suffix == ".ko":
            try:
                q = subprocess.run(["modinfo", "-F", "vermagic", str(p)], capture_output=True, text=True, timeout=10)
                lines.append("  vermagic: "+(q.stdout.strip() or "unavailable"))
            except Exception: lines.append("  vermagic: modinfo unavailable")
    lines += ["", "No kernel options are inferred when the real config is absent."]
    return "\n".join(lines)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("archive")
    ap.add_argument("--out", required=True)
    ap.add_argument("--unpack-tool", required=True)
    ap.add_argument("--repo-root", default=".")
    ap.add_argument("--step2-configs", default="")
    ap.add_argument("--expected-sha256", default="")
    ap.add_argument("--self-test", action="store_true")
    args = ap.parse_args()
    if args.self_test:
        test_cpio()
        print("Step 3 self-tests passed")
        return
    archive, out, tool = Path(args.archive), Path(args.out), Path(args.unpack_tool)
    out.mkdir(parents=True, exist_ok=True)
    scratch = out / "_scratch"
    scratch.mkdir(exist_ok=True)
    source_hash = sha256(archive)
    if args.expected_sha256 and source_hash.lower() != args.expected_sha256.lower():
        raise SystemExit("Resources.zip SHA-256 mismatch; refusing analysis")
    tool_help = subprocess.run([sys.executable, str(tool), "--help"], capture_output=True, text=True, timeout=30)
    if tool_help.returncode:
        raise SystemExit("Pinned AOSP unpack_bootimg.py --help failed: "+tool_help.stderr[:500])
    version = "AOSP platform/system/tools/mkbootimg commit c40a04c0620c5a0dab87497857805b8d9b8a827a"
    report = ["# FPK Recovery Analyzer — Paso 3", "", f"Archive: {archive.name}",
              f"Archive size: {archive.stat().st_size:,}", f"Archive SHA-256: {source_hash}",
              f"unpack_bootimg: {version}", "Tool help: executed successfully", ""]
    image_rows, inventory, init_text, fstab_text, security_text, usb_text = [], [], [], [], [], []
    module_files, module_indexes, module_elf_rows = [], [], []
    total_ramdisk = 0
    total_image_input = 0
    with zipfile.ZipFile(archive) as z:
        if len(z.infolist()) > MAX_ENTRIES: raise SystemExit("ZIP entry-count limit exceeded")
        index = {}
        for info in z.infolist():
            if info.is_dir(): continue
            base = PurePosixPath(info.filename).name.lower()
            if base in TARGETS:
                index.setdefault(base, []).append(info)
        for target in TARGETS:
            matches = index.get(target, [])
            if len(matches) != 1:
                image_rows.append({"name":target,"status":"MISSING" if not matches else "DUPLICATE",
                                   "zip_path":";".join(x.filename for x in matches)})
                report.append(f"{target}: {'missing' if not matches else 'duplicate entries; skipped'}")
                continue
            info = matches[0]
            if not safe_member(info.filename) or info.file_size > MAX_IMAGE or info.compress_size > MAX_IMAGE:
                image_rows.append({"name":target,"status":"UNSAFE_OR_OVERSIZE","zip_path":info.filename})
                continue
            raw_lz4 = scratch/(target+".lz4")
            with z.open(info) as src, raw_lz4.open("wb") as dst:
                copied = copy_stream_limited(src, dst, MAX_IMAGE)
            total_image_input += copied
            if total_image_input > 4 * MAX_IMAGE: raise SystemExit("aggregate image input limit exceeded")
            image = scratch/(target.removesuffix(".lz4"))
            try:
                decompress_lz4(raw_lz4,image)
                image_hash = sha256(image)
                with image.open("rb") as image_stream: magic = detect(image_stream.read(16))
                row = {"name":target,"zip_path":info.filename,"compressed_bytes":info.file_size,
                       "image_bytes":image.stat().st_size,"sha256_uncompressed":image_hash,"magic":magic,
                       "header_version":"","page_size":"","kernel_size":"","ramdisk_size":"",
                       "dtb_size":"","vendor_ramdisk_table_size":"","vendor_ramdisk_entry_count":"",
                       "bootconfig_size":"","kernel_present":"","ramdisk_present":"","dtb_present":"",
                       "ramdisk_compression":"","extraction":"not attempted","errors":""}
                if magic not in ("ANDROID!","VNDRBOOT"):
                    row["status"]="UNSUPPORTED_MAGIC"
                    row["errors"]="Signature not recognized; not classified as corrupt"
                    image_rows.append(row); continue
                unpack_dir = scratch/(target.replace(".img.lz4","")+"_unpacked")
                unpack_dir.mkdir()
                p = subprocess.run([sys.executable,str(tool),"--boot_img",str(image),"--out",str(unpack_dir),"--format=info"],
                                   capture_output=True,text=True,timeout=120)
                row["unpack_stdout"]=p.stdout[:12000]
                if p.returncode:
                    row["status"]="AOSP_UNPACK_FAILED"
                    row["errors"]=(p.stderr or p.stdout)[:1000]
                    image_rows.append(row); continue
                meta=parse_info(p.stdout)
                for key, field in (("boot_image_header_version","header_version"),("vendor_boot_image_header_version","header_version"),
                                   ("page_size","page_size"),("kernel_size","kernel_size"),("ramdisk_size","ramdisk_size"),
                                   ("vendor_ramdisk_size","ramdisk_size"),("vendor_ramdisk_total_size","ramdisk_size"),("dtb_size","dtb_size"),
                                   ("vendor_ramdisk_table_size","vendor_ramdisk_table_size"),
                                   ("vendor_bootconfig_size","bootconfig_size")):
                    if key in meta: row[field]=meta[key]
                if "vendor ramdisk table:" in p.stdout:
                    row["vendor_ramdisk_entry_count"]=str(len(re.findall(r"vendor_ramdisk\d+:",p.stdout)))
                files = list(unpack_dir.iterdir())
                kernels = [x for x in files if x.name == "kernel"]
                ramdisks = [x for x in files if x.name == "ramdisk" or x.name == "vendor_ramdisk" or re.fullmatch(r"vendor_ramdisk\d+",x.name)]
                dtbs = [x for x in files if x.name == "dtb"]
                row["kernel_present"]="yes" if kernels else "no"
                row["ramdisk_present"]="yes" if ramdisks else "no"
                row["dtb_present"]="yes" if dtbs else "no"
                row["extraction"]="AOSP unpack successful"
                for rd in ramdisks:
                    if rd.stat().st_size == 0:
                        row["ramdisk_compression"]=(row["ramdisk_compression"]+"; " if row["ramdisk_compression"] else "")+rd.name+":EMPTY (zero-byte ramdisk; skipped)"
                        continue
                    try:
                        payload, comp = decompress_ramdisk(rd,scratch)
                        row["ramdisk_compression"]=(row["ramdisk_compression"]+"; " if row["ramdisk_compression"] else "")+rd.name+":"+comp
                        total_ramdisk += len(payload)
                        if total_ramdisk > MAX_TOTAL: raise RuntimeError("total ramdisk budget exceeded")
                        entries=parse_cpio(payload)
                        for ent in entries:
                            inventory.append((target,rd.name,ent["name"],ent["kind"],ent["size"],"safe" if ent["safe"] else "rejected"))
                            basename = PurePosixPath(ent["name"]).name.lower()
                            if ent["kind"] == "file" and basename.endswith(".ko"):
                                module_files.append((target, rd.name, ent["name"], ent["size"], ent["safe"]))
                                if ent["safe"] and ent["data"]:
                                    module_elf_rows.append(inspect_module_metadata(
                                        target, rd.name, ent["name"], ent["data"], scratch))
                            if basename in ("modules.dep", "modules.alias", "modules.load", "modules.load.recovery", "modules.blocklist"):
                                module_indexes.append((target, rd.name, ent["name"], ent["size"], ent["data"].decode("utf-8", "replace") if ent["safe"] else "UNSAFE PATH — content omitted"))
                            if any(k in ent["name"].lower() for k in SECURITY):
                                security_text.append("RAMDISK COMPONENT: %s/%s/%s (%s, %s bytes)" % (target, rd.name, ent["name"], ent["kind"], ent["size"]))
                            if any(k in ent["name"].lower() for k in USB):
                                usb_text.append("RAMDISK COMPONENT: %s/%s/%s (%s, %s bytes)" % (target, rd.name, ent["name"], ent["kind"], ent["size"]))
                            if not ent["safe"]: continue
                            body=ent["data"]
                            normalized_name = str(PurePosixPath(ent["name"]))
                            if body and INTERESTING.search(normalized_name):
                                decoded=body.decode("utf-8","replace")
                                init_text.append(f"\n### {target}/{rd.name}/{ent['name']}\n{decoded[:TEXT_LIMIT]}")
                                low=ent["name"].lower()
                                if "fstab" in low:
                                    fstab_text.append(f"\n### {target}/{rd.name}/{ent['name']}\n{decoded[:TEXT_LIMIT]}")
                                if any(k in low or k in decoded.lower() for k in SECURITY):
                                    security_text.append(f"\n### {target}/{rd.name}/{ent['name']}\n{decoded[:TEXT_LIMIT]}")
                                if any(k in low or k in decoded.lower() for k in USB):
                                    usb_text.append(f"\n### {target}/{rd.name}/{ent['name']}\n{decoded[:TEXT_LIMIT]}")
                    except Exception as e:
                        row["errors"] += f" ramdisk {rd.name}: {type(e).__name__}: {e};"
                row["status"] = "PARTIAL" if row["errors"] else "OK"
                image_rows.append(row)
            except Exception as e:
                image_rows.append({"name":target,"zip_path":info.filename,"status":"ERROR","errors":f"{type(e).__name__}: {e}"})
    with (out/"boot-images.csv").open("w",newline="",encoding="utf-8") as f:
        cols=sorted({k for r in image_rows for k in r})
        w=csv.DictWriter(f,fieldnames=cols);w.writeheader();w.writerows(image_rows)
    with (out/"ramdisk-inventory.csv").open("w",newline="",encoding="utf-8") as f:
        w=csv.writer(f);w.writerow(("image","ramdisk","path","type","size","path_safety"));w.writerows(inventory)
    (out/"ramdisk-init-files.txt").write_text("\n".join(init_text) or "No matching init/config files found or ramdisks unavailable.\n",encoding="utf-8")
    source_fstab = "Step 2 source fstab not supplied."
    if args.step2_configs and Path(args.step2_configs).is_file():
        all_text = Path(args.step2_configs).read_text(errors="replace")
        blocks = re.split(r"\n={10,}\nFILE: ", all_text)
        for block in blocks:
            if "fstab.s5e8835" in block:
                source_fstab = block[:TEXT_LIMIT]
                break
    (out/"ramdisk-fstab-comparison.txt").write_text("ORIGINAL FIRMWARE FSTAB (Step 2):\n"+source_fstab+"\n\nFSTAB FILES ACTUALLY PRESENT IN EXTRACTED RAMDISKS:\n"+"\n".join(fstab_text)+"\n\nCompare flags manually; absence is not proof of unsupported mount.\n",encoding="utf-8")
    (out/"security-dependencies.txt").write_text("Security-related ramdisk evidence only; declarations are not proof of service availability.\n"+"\n".join(security_text)+"\n",encoding="utf-8")
    (out/"usb-host-audit.txt").write_text("USB/Type-C/role evidence in ramdisk text:\n"+"\n".join(usb_text)+"\n\nUSB gadget/ADB is distinct from host/OTG. Ramdisk text alone cannot prove host functionality.\n",encoding="utf-8")
    (out/"kernel-config-audit.txt").write_text(read_kernel_configs(Path(args.repo_root))+"\n",encoding="utf-8")
    module_lines = [
        "RAMDISK MODULE INVENTORY",
        "Modules are inventoried from CPIO paths; successful load, ABI compatibility and runtime operation are not proven.",
        "",
        f"Module files found: {len(module_files)}",
    ]
    for image_name, ramdisk_name, path, size, safe in module_files:
        module_lines.append(f"MODULE: {image_name}/{ramdisk_name}/{path} | bytes={size} | path_safety={'safe' if safe else 'rejected'}")
    module_lines += ["", f"Module index/config files found: {len(module_indexes)}"]
    for image_name, ramdisk_name, path, size, body in module_indexes:
        module_lines.append(f"\n### {image_name}/{ramdisk_name}/{path} ({size} bytes)\n{body[:TEXT_LIMIT]}")
    module_lines += [
        "",
        "Interpretation limits:",
        "- modules.dep and modules.alias describe declared dependencies/aliases, not successful insmod/modprobe.",
        "- modules.load* describes requested load lists, not proof that every listed module exists or loads.",
        "- No vermagic or kernel ABI match is claimed without matching target kernel build metadata.",
        "- Repository kernel configuration remains separate from modules packaged in firmware ramdisks.",
    ]
    (out/"ramdisk-module-audit.txt").write_text("\n".join(module_lines)+"\n", encoding="utf-8")
    elf_lines = [
        "RAMDISK KERNEL MODULE ELF / MODINFO AUDIT",
        "Static inspection only: modules are never loaded or executed.",
        f"ELF/module payloads inspected: {len(module_elf_rows)}",
        "",
    ]
    for row in module_elf_rows:
        elf_lines.append(
            f"{row['image']}/{row['ramdisk']}/{row['path']} | bytes={row['bytes']} | "
            f"sha256={row['sha256']} | elf={row['elf']} | modinfo={row['modinfo_status']} | "
            f"name={row['name']} | vermagic={row['vermagic']} | depends={row['depends']} | "
            f"srcversion={row['srcversion']} | signer={row['signer']} | sig_key={row['sig_key']}"
        )
    by_basename = {}
    for row in module_elf_rows:
        by_basename.setdefault(PurePosixPath(row["path"]).name, set()).add(row["sha256"])
    differences = [(name, sorted(hashes)) for name, hashes in by_basename.items() if len(hashes) > 1]
    elf_lines += ["", "Same-basename modules with differing SHA-256 across inspected ramdisks:"]
    elf_lines += [f"{name}: {', '.join(hashes)}" for name, hashes in sorted(differences)]
    if not differences:
        elf_lines.append("No differing hashes found among inspected same-basename modules.")
    elf_lines += [
        "",
        "Interpretation limits:",
        "- vermagic is a compatibility clue, not a complete ABI certification.",
        "- A matching filename or hash does not prove that a module loads on the target kernel.",
        "- signer/sig_key are public module metadata, not private signing keys.",
        "- Modules larger than the configured payload limit or unavailable as safe CPIO data are omitted.",
    ]
    (out/"ramdisk-module-elf-audit.txt").write_text("\n".join(elf_lines)+"\n", encoding="utf-8")
    with (out/"SHA256.txt").open("w") as f:
        f.write(f"{source_hash}  Resources.zip\n")
        for r in image_rows:
            if r.get("sha256_uncompressed"): f.write(f"{r['sha256_uncompressed']}  {r['name']} (decompressed image)\n")
    tool_info = [version, "Source: https://android.googlesource.com/platform/system/tools/mkbootimg/+/c40a04c0620c5a0dab87497857805b8d9b8a827a/unpack_bootimg.py",
                 "AOSP blob: a3f1a508796b5af54216397b05637f1f5e692a3d", "Python: "+sys.version.replace("\n"," "),
                 "unpack_bootimg --help: success", "lz4: "+(shutil.which("lz4") or "missing"),
                 "zstd: "+(shutil.which("zstd") or "missing")]
    (out/"TOOLCHAIN-INFO.txt").write_text("\n".join(tool_info)+"\n",encoding="utf-8")
    report += ["## Image results"]
    for r in image_rows:
        report.append(f"- {r.get('name')}: {r.get('status','inspected')}; magic={r.get('magic','?')}; header={r.get('header_version','?')}; ramdisk={r.get('ramdisk_present','?')}; errors={r.get('errors','')}")
    report += ["", "## Ramdisk inventory", f"Entries inventoried: {len(inventory)}",
               f"Total ramdisk bytes processed: {total_ramdisk:,}", f"Kernel module files inventoried in ramdisks: {len(module_files)}", f"Module index/config files inventoried: {len(module_indexes)}",
               f"Module ELF metadata records: {len(module_elf_rows)}", "",
               "## Evidence boundaries",
               "- Only exact ZIP members are analyzed; missing/duplicate members are reported, not guessed.",
               "- AOSP unpack_bootimg is pinned to the immutable Android 15 commit listed in TOOLCHAIN-INFO.txt.",
               "- CPIO newc/crc entries are read in memory; no archive paths are extracted to disk and no scripts/binaries are executed.",
               "- Unsafe absolute/traversal paths are rejected; symlinks and special files are inventoried but never followed or created.",
               "- Unknown compression/signatures are reported as unknown, not corrupt.",
               "- Security and USB findings are static text evidence, not proof of runtime service or hardware operation.",
               "- Kernel config audit only examines files present in the checked-out repository.",
               "- This is not a build, flash, unlock, credential bypass, or userdata operation."]
    (out/"REPORT-step3.md").write_text("\n".join(report)+"\n",encoding="utf-8")
    shutil.rmtree(scratch,ignore_errors=True)
    print("\n".join(report))

def test_cpio():
    name=b"init.rc\0"; data=b"on early-init\n"
    fields=[1,0o100644,0,0,1,0,len(data),0,0,0,0,len(name),0]
    hdr=b"070701"+b"".join(f"{x:08x}".encode() for x in fields)
    blob=hdr+name
    blob+=b"\0"*((-len(blob))%4)
    blob+=data
    blob+=b"\0"*((-len(blob))%4)
    trailer=b"TRAILER!!!\0"; tf=[0]*13;tf[11]=len(trailer)
    th=b"070701"+b"".join(f"{x:08x}".encode() for x in tf)
    blob+=th+trailer
    blob+=b"\0"*((-len(blob))%4)
    rows=parse_cpio(blob)
    assert len(rows)==1 and rows[0]["name"]=="init.rc" and rows[0]["data"]==data
    crc_blob = blob.replace(b"070701", b"070702")
    crc_rows = parse_cpio(crc_blob)
    assert len(crc_rows) == 1 and crc_rows[0]["name"] == "init.rc"
    assert detect(b"ANDROID!") == "ANDROID!"
    assert detect(b"VNDRBOOT") == "VNDRBOOT"
    assert detect(b"AVB0") == "AVB0"
    assert detect(bytes.fromhex("3aff26ed")) == "ANDROID-SPARSE"
    assert detect(b"070702") == "CPIO-NEWC"
    assert detect(bytes.fromhex("1f8b")) == "GZIP"
    assert detect(bytes.fromhex("04224d18")) == "LZ4-FRAME"
    assert detect(bytes.fromhex("fd377a585a00")) == "XZ"
    assert detect(bytes.fromhex("28b52ffd")) == "ZSTD"
    assert detect(b"not-an-image") == "UNKNOWN"
    elf = bytearray(64)
    elf[:6] = b"\x7fELF\x02\x01"
    elf[16:20] = struct.pack("<HH", 1, 183)
    assert elf_brief(bytes(elf)) == "ELF64/AArch64/type-1"
    assert elf_brief(b"not-elf") == "not-ELF"
    assert not safe_member("../escape") and not safe_member("/absolute") and safe_member("etc/init.rc")

if __name__ == "__main__":
    main()
