#!/usr/bin/env python3
"""Select and apply a reviewed, source-specific SUSFS patchset fail-closed."""
from __future__ import annotations
import argparse, hashlib, json, re, shutil, subprocess, sys, tempfile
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

# A patch must never remove or rewrite Samsung security enforcement paths.
# Any overlap requires a manually reviewed adaptation around OEM protections.
PROTECTED_REMOVALS = re.compile(
 r"CONFIG_SECURITY_DEFEX|CONFIG_KDP(?:_NS)?\b|task_defex_enforce|"
 r"security_sb_mount|security_inode_(?:getattr|permission)|"
 r"CONFIG_RKP|CONFIG_PROCA|CONFIG_CFI|selinux_enforcing|selinux_enabled"
)

def audit_security_preservation(patch_text: str, patch_name: str) -> None:
 # SUSFS must never alter generated configs, Samsung defconfigs, or the
 # dedicated security subsystem. Configuration changes belong to an explicit,
 # separately reviewed FPK change, not an imported SUSFS patch.
 forbidden_paths = re.compile(r"(?:^|/)(?:\\.config|[^/]*_defconfig|defconfig)$|^arch/[^/]+/configs/|^security/")
 declared_paths = set()
 for line in patch_text.splitlines():
  if line.startswith("diff --git "):
   match = re.match(r"diff --git a/(.+) b/(.+)$", line)
   if match:
    declared_paths.update((match.group(1), match.group(2)))
  elif line.startswith("--- a/"):
   declared_paths.add(line[6:].split("\\t", 1)[0])
  elif line.startswith("+++ b/"):
   declared_paths.add(line[6:].split("\\t", 1)[0])
 protected = sorted(path for path in declared_paths if forbidden_paths.search(path))
 if protected:
  raise ValueError(
   f"{patch_name} modifies a protected configuration/security path "
   f"({', '.join(protected)}); SUSFS patches may not change Samsung security configuration"
  )
 removed = [
  line[1:].strip() for line in patch_text.splitlines()
  if line.startswith("-") and not line.startswith("---")
 ]
 violations = [line for line in removed if PROTECTED_REMOVALS.search(line)]
 if violations:
  sample = "; ".join(violations[:4])
  raise ValueError(
   f"{patch_name} removes or rewrites Samsung security enforcement "
   f"content ({sample}); adapt SUSFS around OEM protections"
  )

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
    touched=set()
    for patch_path,name,digest in verified:
     text=patch_path.read_text(encoding="utf-8",errors="replace")
     audit_security_preservation(text, name)
     for line in text.splitlines():
      candidate=None
      if line.startswith("diff --git "):
       match=re.match(r"diff --git a/(.+) b/(.+)$",line)
       if match: touched.update((match.group(1),match.group(2)))
      elif line.startswith("--- a/"):
       candidate=line[6:].split("\\t",1)[0]
      elif line.startswith("+++ b/"):
       candidate=line[6:].split("\\t",1)[0]
      if candidate: touched.add(candidate)
    if not touched: raise ValueError("patchset does not declare any safe source paths")
    safe_paths=[]
    for rel in sorted(touched):
     item=Path(rel)
     if item.is_absolute() or ".." in item.parts or not item.parts:
      raise ValueError(f"unsafe path in patchset: {rel}")
     resolved=(a.source/item).resolve()
     if a.source.resolve() not in resolved.parents:
      raise ValueError(f"patch path escapes Samsung source: {rel}")
     safe_paths.append(item)
    # Test patches in their declared order on a temporary overlay containing
    # only touched files. This catches inter-patch conflicts before touching
    # the real Samsung tree and avoids copying the multi-gigabyte source tree.
    with tempfile.TemporaryDirectory(prefix="fpk-susfs-preflight-") as td:
     trial=Path(td)/"trial"; trial.mkdir()
     for rel in safe_paths:
      original=a.source/rel
      if original.is_file():
       target=trial/rel; target.parent.mkdir(parents=True,exist_ok=True)
       shutil.copy2(original,target)
     for patch_path,name,digest in verified:
      subprocess.run(["git","apply","--check","--whitespace=error",str(patch_path)],cwd=trial,check=True)
      subprocess.run(["git","apply","--whitespace=error",str(patch_path)],cwd=trial,check=True)
     # Keep backups of all touched files so an unexpected I/O/apply failure
     # during the real application can be rolled back completely.
     backup=Path(td)/"backup"; backup.mkdir()
     existed={}
     for rel in safe_paths:
      original=a.source/rel
      existed[str(rel)]=original.is_file()
      if original.is_file():
       target=backup/rel; target.parent.mkdir(parents=True,exist_ok=True)
       shutil.copy2(original,target)
     try:
      for patch_path,name,digest in verified:
       subprocess.run(["git","apply","--whitespace=error",str(patch_path)],cwd=a.source,check=True)
     except Exception:
      for rel in safe_paths:
       original=a.source/rel; saved=backup/rel
       if existed[str(rel)] and saved.is_file():
        original.parent.mkdir(parents=True,exist_ok=True); shutil.copy2(saved,original)
       elif original.exists():
        original.unlink()
      raise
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
