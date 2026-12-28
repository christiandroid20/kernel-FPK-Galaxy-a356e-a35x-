#!/usr/bin/env bash
# Package build artifacts only. This does NOT create a flashable installer.
# Usage: tools/package.sh <dist_directory> <output.tar.gz>
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <dist_directory> <output.tar.gz>" >&2
  exit 2
fi

DIST=$(realpath "$1")
OUTPUT=$(realpath -m "$2")
for file in Image .config Module.symvers s5e8835.dtb source.txt SHA256SUMS; do
  [[ -s "$DIST/$file" ]] || { echo "ERROR: missing $file" >&2; exit 1; }
done
for dir in modules dtbo; do
  [[ -d "$DIST/$dir" && -n "$(ls -A "$DIST/$dir" 2>/dev/null)" ]] || {
    echo "ERROR: $dir is empty or missing" >&2
    exit 1
  }
done
(cd "$DIST" && sha256sum --quiet -c SHA256SUMS)
mkdir -p "$(dirname "$OUTPUT")"
tar -czf "$OUTPUT" -C "$DIST" .
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
echo "Build artifacts packaged (NOT flashable): $OUTPUT"
