#!/usr/bin/env python3
"""Self-tests for SUSFS patchset selection and fail-closed application."""
import hashlib, json, subprocess, sys, tempfile
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
RUNNER=ROOT/"tools/apply_susfs_patchset.py"
SHA="15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31"

def invoke(source, patches, report, enabled):
 return subprocess.run([sys.executable,str(RUNNER),"--android","15","--source-sha256",SHA,
  "--source",str(source),"--patch-root",str(patches),"--output",str(report),"--enabled",enabled],
  text=True,capture_output=True)

def main():
 with tempfile.TemporaryDirectory(prefix="fpk-susfs-test-") as td:
  root=Path(td); src=root/"src"; src.mkdir(); (src/"sample.txt").write_text("before\n")
  patches=root/"patches"; folder=patches/"oneui7-5.15.153"; folder.mkdir(parents=True)
  manifest=folder/"manifest.json"; report=root/"report.json"
  pending={"status":"port_pending"}
  manifest.write_text(json.dumps(pending))
  off=invoke(src,patches,report,"0")
  assert off.returncode==0 and json.loads(report.read_text())["status"]=="disabled"
  blocked=invoke(src,patches,report,"1")
  assert blocked.returncode!=0 and json.loads(report.read_text())["status"]=="blocked"
  patch="--- a/sample.txt\n+++ b/sample.txt\n@@ -1 +1 @@\n-before\n+after\n"
  patch_path=folder/"0001-susfs-port.patch"; patch_path.write_text(patch)
  digest=hashlib.sha256(patch.encode()).hexdigest()
  ready={"status":"ready","kernel_version":"5.15.153","source_archive_sha256":SHA,
   "upstream":{"repository":"https://gitlab.com/simonpunk/susfs4ksu","ref":"gki-android13-5.15","version":"2.4.0","commit":"35502a890473569883e58e5a0c986c7dbffaddfa"},"patches":[{"file":patch_path.name,"sha256":digest}]}
  manifest.write_text(json.dumps(ready))
  applied=invoke(src,patches,report,"1")
  assert applied.returncode==0, applied.stderr
  assert (src/"sample.txt").read_text()=="after\n"
  result=json.loads(report.read_text())
  assert result["status"]=="patches_applied" and result["patches"][0]["status"]=="applied"

  # Two individually applicable patches conflict when composed. The runner
  # must reject the combined patchset without leaving the first hunk applied.
  (src/"sample.txt").write_text("before\\n")
  patch2="--- a/sample.txt\\n+++ b/sample.txt\\n@@ -1 +1 @@\\n-before\\n+other\\n"
  patch2_path=folder/"0002-conflicting.patch"; patch2_path.write_text(patch2)
  digest2=hashlib.sha256(patch2.encode()).hexdigest()
  ready["patches"].append({"file":patch2_path.name,"sha256":digest2})
  manifest.write_text(json.dumps(ready))
  conflict=invoke(src,patches,report,"1")
  assert conflict.returncode!=0
  assert (src/"sample.txt").read_text()=="before\\n"
  assert json.loads(report.read_text())["status"]=="blocked"
 print("SUSFS patchset runner self-test: PASS (fail-closed and atomic conflict rejection)")

if __name__=="__main__": main()
