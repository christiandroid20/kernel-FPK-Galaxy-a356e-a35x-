#!/usr/bin/env bash
# Reproducible development build. Release signing is intentionally external.
set -euo pipefail
APP_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT_DIR="$(cd "$APP_DIR/.." && pwd)"
command -v gradle >/dev/null 2>&1 || {
  echo "ERROR: instala Gradle 8.9 y Android SDK 35." >&2
  exit 1
}
command -v javac >/dev/null 2>&1 || { echo "ERROR: falta JDK 17." >&2; exit 1; }
command -v java >/dev/null 2>&1 || { echo "ERROR: falta Java." >&2; exit 1; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
javac --release 8 -d "$TMP/classes" \
  "$APP_DIR/src/io/fpk/manager/Core.java" \
  "$APP_DIR/test/CoreTest.java"
java -cp "$TMP/classes" CoreTest

gradle --no-daemon -p "$ROOT_DIR" :app:assembleDebug
echo "APK debug: $APP_DIR/build/outputs/apk/debug/app-debug.apk"
echo "Este APK es de desarrollo; la firma de distribución debe gestionarse fuera de CI."
