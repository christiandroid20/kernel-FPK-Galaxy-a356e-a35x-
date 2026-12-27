#!/usr/bin/env bash
# Build de diagnóstico del prototipo Java. Requiere Android SDK platform 23,
# aapt, apksigner, zipalign, dalvik-exchange, javac y keytool.
set -euo pipefail
cd "$(dirname "$0")"

JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
for tool in javac keytool aapt apksigner zipalign dalvik-exchange; do
  command -v "$tool" >/dev/null 2>&1 || {
    echo "ERROR: falta la herramienta requerida: $tool" >&2
    exit 1
  }
done
[[ -s "$JAR" ]] || { echo "ERROR: no existe Android JAR: $JAR" >&2; exit 1; }

rm -rf out
mkdir -p out/classes out/test
javac --release 8 -cp "$JAR" -d out/classes src/io/fpk/manager/*.java
javac --release 8 -cp "out/classes:$JAR" -d out/test test/CoreTest.java

F="$PWD/out/fakesys"
mkdir -p "$F/kernel/fpk" "$F/kernel/gpu"
printf 'balanced\n' > "$F/kernel/fpk/profile"
printf '221000 351000 455000 552000 650000 754000 845000 949000\n' > "$F/kernel/gpu/gpu_freq_table"
printf '0\n' > "$F/kernel/gpu/gpu_min_clock"
printf '0\n' > "$F/kernel/gpu/gpu_max_clock"
java -cp "out/classes:out/test" CoreTest "$F"

dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
aapt package -f -M AndroidManifest.xml -S res -I "$JAR" -F out/unsigned.apk
(cd out && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 out/unsigned.apk out/aligned.apk

# Clave efímera solo para artefactos de CI/desarrollo; nunca se versiona.
keytool -genkeypair -noprompt -keystore out/ephemeral-test-key.jks \
  -storepass android -keypass android -alias fpk-test -keyalg RSA \
  -keysize 2048 -validity 2 -dname "CN=FPK Ephemeral Test"
apksigner sign --ks out/ephemeral-test-key.jks --ks-pass pass:android \
  --key-pass pass:android --out out/FPK-Manager-experimental.apk out/aligned.apk
apksigner verify out/FPK-Manager-experimental.apk
echo "APK experimental: app/out/FPK-Manager-experimental.apk"
echo "La clave de firma es efímera; no usar este APK como canal de actualización."
