#!/usr/bin/env python3
"""Self-test for the read-only SUSFS source compatibility inventory."""
import subprocess
import sys
from pathlib import Path

script = Path(__file__).with_name("audit_susfs_compat.py")
subprocess.run([sys.executable, str(script), "--self-test"], check=True)
print("SUSFS source audit test wrapper: PASS")
