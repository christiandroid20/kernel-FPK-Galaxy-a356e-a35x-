#!/usr/bin/env python3
"""Select and apply a reviewed, source-specific SUSFS patchset fail-closed."""
from __future__ import annotations
import argparse, hashlib, json, re, subprocess, sys
from datetime import datetime, timezone
from pathlib import Path

SOURCES = {
 "15": {"version":"5.15.153","sha256":"15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31","directory":"oneui7-5.15.153"},
 "16": {"version":"5.15.180","sha256":"797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751","directory":"oneui8-5.15.180"},
 "17": {"version":"5.15.197","sha256":"cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c","directory":"oneui9-5.15.197"},
}
UPSTREAM = "https://gitlab.com/simonpunk/susfs4ksu"
UPSTREAM_REF = "gki-android13-5.15"
UPSTREAM_VERSION = "2.4.0"
UPSTREAM_COMMIT = "35502a890473569883e58e5a0c986c7dbffaddfa"

def sha(path: Path) -> str:
 h=hashlib.sha256()
 with path.open("rb") as f:
  for block in iter(lambda:f.read(1024*1024),b""): h.update(block)
 return h.hexdigest()

def main():
 p=argparse.ArgumentParser()
 p.add_argument("--android",choices=SOURCES,required=True)
 p.add_argument("--source-sha256",required=True)
 p.add_argument("--source",type=Path,required=True)
 p.add_argument("--patch-root",type=Path,required=True)
 p.add_argument("--output",type=Path,required=True)
 p.add_argument("--enabled",choices=("0","1"),default="0")
 a=p.parse_args()
 spec=SOURCES[a.android]; manifest_path=a.patch_root/spec["directory"]/"manifest.json"
 report={"schema":1,"created_utc":datetime.now(timezone.utc).isoformat(),"android":a.android,
  "one_ui":{"15":"7","16":"8","17":"9"}[a.android],"kernel_version":spec["version"],
  "source_archive_sha256":a.source_sha256,"patchset":spec["directory"],"susfs_enabled":a.enabled=="1",
  "upstream":{"repository":UPSTREAM,"ref":UPSTREAM_REF,"version":UPSTREAM_VERSION,"commit":UPSTREAM_COMMIT},
  "status":"disabled" if a.enabled=="0" else "blocked","patches":[],"protections_preserved_by_policy":
  ["DEFEX","KDP","KDP_NS","RKP","PROCA","CFI","SELinux Enforcing"],"errors":[]}
 try:
  if a.source_sha256 != spec["sha256"]: raise ValueError("source ZIP SHA-256 does not match selected Android release")
  if a.enabled=="0":
   report["note"]="SUSFS disabled; source audit runs separately and no source files are modified by this selector."
  else:
   if not manifest_path.is_file(): raise ValueError(f"missing patchset manifest: {manifest_path}")
   m=json.loads(manifest_path.read_text())
   if m.get("status")!="ready": raise ValueError("patchset is not marked ready; SUSFS=1 is fail-closed until port and review are complete")
   commit=m.get("upstream",{}).get("commit")
   if commit != UPSTREAM_COMMIT: raise ValueError("manifest upstream commit does not match the reviewed SUSFS v2.4.0 pin")
   if m.get("upstream",{}).get("repository") != UPSTREAM or m.get("upstream",{}).get("ref") != UPSTREAM_REF or m.get("upstream",{}).get("version") != UPSTREAM_VERSION: raise ValueError("manifest upstream repository/ref/version mismatch")
   if m.get("kernel_version")!=spec["version"] or m.get("source_archive_sha256")!=spec["sha256"]: raise ValueError("manifest source identity mismatch")
   entries=m.get("patches")
   if not isinstance(entries,list) or not entries: raise ValueError("ready patchset must list at least one patch")
   verified=[]
   for item in entries:
    path=(manifest_path.parent/item["file"]).resolve()
    if manifest_path.parent.resolve() not in path.parents or not path.is_file(): raise ValueError("patch path missing or escapes patchset directory")
    digest=sha(path)
    if digest!=item.get("sha256"): raise ValueError(f"patch SHA-256 mismatch: {item['file']}")
    verified.append((path,item["file"],digest))
   if verified:
    patch_paths=[str(path) for path,name,digest in verified]
    # Validate the complete ordered patchset as one transaction. Checking
    # patches individually against the pristine tree can miss inter-patch conflicts.
    subprocess.run(["git","apply","--check","--whitespace=error",*patch_paths],cwd=a.source,check=True)
    subprocess.run(["git","apply","--whitespace=error",*patch_paths],cwd=a.source,check=True)
    for path,name,digest in verified:
     report["patches"].append({"file":name,"sha256":digest,"status":"applied"})
   report["status"]="patches_applied"; report["upstream"]["commit"]=commit
 except Exception as e:
  report["errors"].append(str(e))
  report["status"]="blocked" if a.enabled=="1" else "failed"
  a.output.parent.mkdir(parents=True,exist_ok=True)
  a.output.write_text(json.dumps(report,indent=2,sort_keys=True)+"\n")
  print("ERROR: SUSFS integration: "+str(e),file=sys.stderr)
  return 1
 a.output.parent.mkdir(parents=True,exist_ok=True)
 a.output.write_text(json.dumps(report,indent=2,sort_keys=True)+"\n")
 print(f"SUSFS {report['status']}: Android {a.android} {spec['version']} ({spec['directory']})")
 return 0
if __name__=="__main__": raise SystemExit(main())
