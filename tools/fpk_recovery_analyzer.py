#!/usr/bin/env python3
import argparse,csv,hashlib,re,shutil,subprocess,zipfile
from pathlib import Path,PurePosixPath

KEYS=("fstab","vintf","manifest","compatibility_matrix","keymint","keymaster","gatekeeper","teegris","tzdaemon","tzts","crypto","fscrypt","f2fs","usb","otg","ueventd","init.","permissions","sysconfig")
PARTS=("vendor","product","system","system_ext","odm","vendor_dlkm","system_dlkm","boot","vendor_boot","recovery","dtbo","vbmeta","super","metadata")

def digest(p):
 h=hashlib.sha256()
 with p.open("rb") as f:
  for b in iter(lambda:f.read(8*1024*1024),b""): h.update(b)
 return h.hexdigest()

def kind(p):
 with p.open("rb") as f:b=f.read(4096)
 if b[:4]==bytes.fromhex("3aff26ed"):return "ANDROID-SPARSE"
 if len(b)>1081 and b[1080:1082]==b"\x53\xef":return "EXT4"
 if len(b)>1027 and b[1024:1028]==bytes.fromhex("e2e1f5e0"):return "EROFS"
 return "UNKNOWN"

def main():
 a=argparse.ArgumentParser();a.add_argument("archive");a.add_argument("--out",default="recovery-audit");x=a.parse_args()
 zpath=Path(x.archive);out=Path(x.out);out.mkdir(parents=True,exist_ok=True)
 report=["# FPK Recovery Analyzer","",f"Archive: {zpath.name}",f"Size: {zpath.stat().st_size:,} bytes",f"SHA-256: {digest(zpath)}",""]
 rows=[];configs=[];images=[];total=0
 with zipfile.ZipFile(zpath) as z:
  bad=z.testzip()
  if bad:raise SystemExit("Corrupt ZIP member: "+bad)
  for i in z.infolist():
   if i.is_dir():continue
   p=PurePosixPath(i.filename)
   if p.is_absolute() or ".." in p.parts:
    report.append("Unsafe path skipped: "+i.filename);continue
   n=i.filename;low=n.lower();total+=i.file_size
   cfg=any(k in low for k in KEYS) or Path(low).suffix in (".rc",".xml",".prop",".fstab",".conf",".cfg",".txt",".json")
   img=low.endswith((".img",".img.lz4",".lz4",".bin"))
   cat=("TEE/SECURITY" if any(k in low for k in ("keymint","keymaster","gatekeeper","teegris","tzdaemon")) else "ENCRYPTION" if any(k in low for k in ("fstab","fscrypt","f2fs","vold","metadata")) else "USB/OTG" if any(k in low for k in ("usb","otg","gadget")) else "VINTF" if "vintf" in low or "manifest" in low else "INIT" if "init" in low or "ueventd" in low else "OTHER")
   rows.append((n,i.file_size,i.compress_size,cat,cfg,img))
   if cfg and i.file_size<=2*1024*1024:
    try:
     b=z.read(i)
     if b"\0" not in b[:8192]:configs.append((n,b.decode("utf-8","replace")))
    except Exception as e:report.append(f"Read error {n}: {e}")
   if img:images.append(i)
 with (out/"inventory.csv").open("w",newline="",encoding="utf-8") as f:
  w=csv.writer(f);w.writerow(("path","size_bytes","compressed_bytes","category","text_candidate","image_candidate"));w.writerows(rows)
 report += ["## Inventory",f"Entries: {len(rows)}",f"Uncompressed declared size: {total:,} bytes",f"Image candidates: {len(images)}",""]
 for part in PARTS:
  hits=[r for r in rows if re.search(r"(^|[/_.-])"+re.escape(part)+r"([/_.-]|$)",r[0].lower())]
  if hits:report.append(f"{part}: {len(hits)} matches")
 idir=out/"image-inspection";idir.mkdir(exist_ok=True);report+=["","## Image inspection"]
 for i in images:
  if i.file_size>5*1024**3:report.append(f"{i.filename}: skipped >5GiB");continue
  p=idir/Path(i.filename).name
  with zipfile.ZipFile(zpath) as z2, z2.open(i) as src, p.open("wb") as dst:shutil.copyfileobj(src,dst,4*1024*1024)
  k="LZ4" if p.name.lower().endswith(".lz4") else kind(p)
  if k=="LZ4":
   d=idir/(p.stem+".raw")
   q=subprocess.run(["lz4","-q","-d",str(p),str(d)],capture_output=True,text=True) if shutil.which("lz4") else None
   if q and q.returncode==0 and d.exists():p=d;k=kind(p)
   else:report.append(f"{i.filename}: LZ4 not decompressed");continue
  if k=="EXT4" and shutil.which("debugfs"):
   d=idir/(p.name+".rootfs");d.mkdir(exist_ok=True)
   q=subprocess.run(["debugfs","-R",f"rdump / {d}",str(p)],capture_output=True,text=True)
   report.append(f"{i.filename}: EXT4; extraction "+("completed" if q.returncode==0 else "incomplete"))
  elif k=="EROFS" and shutil.which("fsck.erofs"):
   d=idir/(p.name+".rootfs");d.mkdir(exist_ok=True)
   q=subprocess.run(["fsck.erofs",f"--extract={d}",str(p)],capture_output=True,text=True)
   report.append(f"{i.filename}: EROFS; extraction "+("completed" if q.returncode==0 else "incomplete"))
  else:report.append(f"{i.filename}: {k}; no automatic filesystem extraction")
 with (out/"selected-configs.txt").open("w",encoding="utf-8") as f:
  for n,b in configs:f.write("\n"+"="*70+"\nFILE: "+n+"\n"+"="*70+"\n"+b[:60000]+"\n")
 report += ["","## Selected configuration files"]+[f"- {n} ({len(b)} chars)" for n,b in configs]
 report += ["","## Limits","- Static inspection only; archive contents are never executed.","- Does not access or modify phone data, /data, credentials or user keys.","- Finding a component does not prove recovery/kernel compatibility.","- Android sparse and super.img need a later simg2img/lpunpack stage.","- Does not build or flash recovery."]
 (out/"REPORT.md").write_text("\n".join(report)+"\n",encoding="utf-8")
 print("\n".join(report[:60]));print("Reports:",out)

if __name__=="__main__":main()
