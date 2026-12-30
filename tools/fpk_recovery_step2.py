#!/usr/bin/env python3
"""Second-pass, read-only inspection of Samsung firmware Resources.zip."""
import argparse, csv, hashlib, os, re, shutil, subprocess, tarfile, zipfile
from pathlib import Path, PurePosixPath

KEYS = ("fstab", "vintf", "manifest", "keymint", "keymaster", "gatekeeper",
        "teegris", "tzdaemon", "tzts", "crypto", "fscrypt", "f2fs", "vold",
        "usb", "otg", "ueventd", "init.", "permissions", "sysconfig",
        "recovery", "default.prop", "build.prop")
MAX_TEXT = 2 * 1024 * 1024
MAX_NESTED_FILES = 25000
LZ4_TIMEOUT_SECONDS = 900

class DecompressionLimitExceeded(RuntimeError):
    pass

def copy_stream_limited(reader, writer, limit):
    """Copy decompressed bytes while enforcing the limit before writing them."""
    total = 0
    while True:
        block = reader.read(1024 * 1024)
        if not block:
            break
        total += len(block)
        if total > limit:
            raise DecompressionLimitExceeded("decompressed output exceeds remaining size budget")
        writer.write(block)
    return total

def decompress_lz4_limited(src, dst, limit):
    """Decompress one LZ4 member without allowing unbounded scratch-file growth."""
    timeout_bin = shutil.which("timeout")
    lz4_bin = shutil.which("lz4")
    if not timeout_bin or not lz4_bin:
        raise RuntimeError("required timeout/lz4 tool is unavailable")
    if limit <= 0:
        raise RuntimeError("no decompression budget remains")
    command = [timeout_bin, str(LZ4_TIMEOUT_SECONDS) + "s",
               lz4_bin, "-q", "-d", "-c", str(src)]
    proc = subprocess.Popen(command, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
    try:
        with dst.open("wb") as out:
            copy_stream_limited(proc.stdout, out, limit)
        code = proc.wait(timeout=LZ4_TIMEOUT_SECONDS + 5)
        if code:
            raise RuntimeError("lz4/timeout exited with status %d" % code)
    except Exception:
        proc.kill()
        proc.wait()
        try:
            dst.unlink()
        except FileNotFoundError:
            pass
        raise
    return dst.stat().st_size

def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def magic(path):
    with open(path, "rb") as f:
        b = f.read(4096)
    if b.startswith(b"ANDROID!"): return "ANDROID-BOOT-IMAGE"
    if b.startswith(b"PK\x03\x04") or b.startswith(b"PK\x05\x06"): return "ZIP"
    if b.startswith(b"\x1f\x8b"): return "GZIP"
    if b.startswith(b"\x28\xb5\x2f\xfd"): return "ZSTD"
    if b.startswith(b"\x04\x22\x4d\x18") or b.startswith(b"\x02\x21\x4c\x18"): return "LZ4-FRAME/LEGACY"
    if b[:4] == bytes.fromhex("3aff26ed"): return "ANDROID-SPARSE"
    if len(b) > 1081 and b[1080:1082] == b"\x53\xef": return "EXT4"
    if len(b) > 1027 and b[1024:1028] == bytes.fromhex("e2e1f5e0"): return "EROFS"
    if len(b) > 1028 and b[1024:1028] == b"\x10\x20\xf5\xf2": return "F2FS"
    if b.startswith(b"AVB0"): return "AVB-METADATA"
    if b.startswith(b"\x7fELF"): return "ELF"
    if b.startswith(b"070701") or b.startswith(b"070702"): return "CPIO-NEWC"
    if tarfile.is_tarfile(path): return "TAR"
    return "UNKNOWN"

def interesting(name):
    low = name.lower()
    return any(k in low for k in KEYS) or low.endswith((".rc", ".fstab", ".prop", ".xml", ".conf", ".cfg", ".json"))

def add_text(name, data, found):
    if len(data) > MAX_TEXT or b"\0" in data[:8192]:
        return
    try:
        text = data.decode("utf-8")
    except UnicodeDecodeError:
        text = data.decode("utf-8", "replace")
    if text.strip():
        found.append((name, text[:60000]))

def scan_zip_path(path, label, found, inventory, depth=0):
    if depth > 2: return
    try:
        with zipfile.ZipFile(path) as z:
            for idx, info in enumerate(z.infolist()):
                if idx >= MAX_NESTED_FILES: break
                if info.is_dir(): continue
                name = label + "!/" + info.filename
                inventory.append((name, info.file_size, "nested-ZIP"))
                if interesting(info.filename) and info.file_size <= MAX_TEXT:
                    try: add_text(name, z.read(info), found)
                    except Exception: pass
                elif info.filename.lower().endswith(".lz4") and info.file_size <= 512*1024*1024:
                    # Nested LZ4 is recorded; decompression is performed only for top-level Samsung members.
                    inventory.append((name, info.file_size, "nested-LZ4-not-expanded"))
    except Exception:
        pass

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("archive")
    ap.add_argument("--out", default="fpk-recovery-step2")
    ap.add_argument("--max-decompressed-gib", type=float, default=8.0)
    args = ap.parse_args()
    if not (args.max_decompressed_gib > 0 and args.max_decompressed_gib < float("inf")):
        raise SystemExit("--max-decompressed-gib must be a finite positive number")
    archive, out = Path(args.archive), Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    scratch = out / "_scratch"
    scratch.mkdir(exist_ok=True)
    report = ["# FPK Recovery Analyzer — Paso 2", "",
              f"Archivo: {archive.name}", f"Tamaño: {archive.stat().st_size:,} bytes",
              f"SHA-256: {sha256(archive)}", ""]
    inventory, findings, extracted = [], [], []
    total_out = 0
    with zipfile.ZipFile(archive) as z:
        bad = z.testzip()
        if bad: raise SystemExit("ZIP dañado: " + bad)
        for info in z.infolist():
            if info.is_dir(): continue
            name = info.filename
            if PurePosixPath(name).is_absolute() or ".." in PurePosixPath(name).parts:
                report.append(f"Ruta insegura omitida: {name}")
                continue
            lower = name.lower()
            kind = "ZIP-member"
            if lower.endswith(".lz4"):
                temp = scratch / (str(len(inventory)) + ".decompressed")
                src = scratch / (str(len(inventory)) + ".lz4")
                with z.open(info) as r, src.open("wb") as w:
                    shutil.copyfileobj(r, w, 4*1024*1024)
                if not shutil.which("lz4"):
                    kind = "LZ4-tool-missing"
                else:
                    max_total = int(args.max_decompressed_gib * 1024**3)
                    remaining = max_total - total_out
                    try:
                        member_size = decompress_lz4_limited(src, temp, remaining)
                    except Exception as exc:
                        kind = "LZ4-decompression-limited-or-failed"
                        report.append(f"{name}: {kind}; {str(exc)[:240]}")
                        inventory.append((name, info.file_size, kind))
                        if remaining <= 0 or isinstance(exc, DecompressionLimitExceeded):
                            report.append("Límite agregado de descompresión alcanzado; resto omitido.")
                            break
                        continue
                    total_out += member_size
                    kind = magic(temp)
                    if kind == "ZIP":
                        scan_zip_path(temp, name, findings, inventory)
                    elif kind == "TAR":
                        try:
                            with tarfile.open(temp, "r:*") as t:
                                for ti in t:
                                    if not ti.isfile(): continue
                                    inventory.append((name + "!/" + ti.name, ti.size, "nested-TAR"))
                                    if interesting(ti.name) and ti.size <= MAX_TEXT:
                                        f = t.extractfile(ti)
                                        if f: add_text(name + "!/" + ti.name, f.read(MAX_TEXT+1), findings)
                        except Exception as e:
                            report.append(f"{name}: TAR no legible ({e})")
                    elif kind in ("ANDROID-SPARSE", "EXT4", "EROFS", "F2FS",
                                  "ANDROID-BOOT-IMAGE", "CPIO-NEWC"):
                        extracted.append((name, kind, temp.stat().st_size))
                    else:
                        report.append(f"{name}: descomprimido; firma {kind}")
                inventory.append((name, info.file_size, kind))
            else:
                inventory.append((name, info.file_size, magic_from_zip_member(z, info)))
                if interesting(name) and info.file_size <= MAX_TEXT:
                    try: add_text(name, z.read(info), findings)
                    except Exception: pass

    # Keep only text evidence and metadata in the artifact; no raw firmware images.
    with (out/"inventory-step2.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f); w.writerow(("path", "size_bytes", "classification")); w.writerows(inventory)
    with (out/"selected-configs-step2.txt").open("w", encoding="utf-8") as f:
        for name, body in findings:
            f.write("\n" + "="*72 + "\nFILE: " + name + "\n" + "="*72 + "\n" + body + "\n")
    report += ["## Resultados de imágenes descomprimidas",
               f"Bytes descomprimidos acumulados: {total_out:,}",
               f"Particiones/formatos estructurados detectados: {len(extracted)}"]
    report += [f"- {n}: {k}, {size:,} bytes" for n,k,size in extracted]
    report += ["", "## Archivos y componentes relevantes",
               f"Entradas inventariadas (incluye archivos internos): {len(inventory)}",
               f"Configuraciones/textos candidatos recuperados: {len(findings)}"]
    report += [f"- {n}" for n,_ in findings]
    report += ["", "## Alcance y límites",
               "- Inspección estática; no ejecuta binarios ni scripts del firmware.",
               "- No accede al teléfono, no modifica /data ni manipula credenciales o claves.",
               "- No flashea, no construye recovery y no certifica compatibilidad.",
               "- Android sparse, super.img y ramdisk requieren etapas específicas posteriores.",
               "- Los archivos binarios descomprimidos se guardan solo en scratch y no se publican como artifact."]
    (out/"REPORT-step2.md").write_text("\n".join(report) + "\n", encoding="utf-8")
    print("\n".join(report))
    print("Salidas:", out)

def magic_from_zip_member(z, info):
    try:
        with z.open(info) as f:
            b = f.read(4096)
        if b.startswith(b"PK\x03\x04"): return "ZIP"
        if b.startswith(b"ANDROID!"): return "ANDROID-BOOT-IMAGE"
        if b[:4] == bytes.fromhex("3aff26ed"): return "ANDROID-SPARSE"
        return "non-LZ4:" + ("text" if b"\0" not in b[:256] else "binary")
    except Exception:
        return "unreadable"

if __name__ == "__main__":
    main()
