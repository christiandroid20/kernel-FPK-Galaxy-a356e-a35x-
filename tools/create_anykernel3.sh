#!/usr/bin/env bash
# Build a device-checked AnyKernel3 installer from verified FPK outputs.
# Usage: tools/create_anykernel3.sh <dist> <output.zip> --android 15|16|17 --variant fpk-stock|fpk-mglru|fpk-performance
set -euo pipefail

if [[ $# -lt 2 ]]; then
  echo "Usage: $0 <dist> <output.zip> --android 15|16|17 --variant fpk-stock" >&2
  exit 2
fi
DIST=$(realpath "$1")
OUTPUT=$(realpath -m "$2")
shift 2
ANDROID=""
VARIANT=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --android) ANDROID="${2:?missing Android version}"; shift 2 ;;
    --variant) VARIANT="${2:?missing variant}"; shift 2 ;;
    *) echo "ERROR: unknown argument: $1" >&2; exit 2 ;;
  esac
done
[[ "$ANDROID" =~ ^(15|16|17)$ ]] || { echo "ERROR: unsupported Android source" >&2; exit 2; }
[[ "$VARIANT" =~ ^(fpk-stock|fpk-mglru|fpk-performance)$ ]] || { echo "ERROR: unsupported variant" >&2; exit 2; }
case "$VARIANT" in
  fpk-stock) EXPECTED_MGLRU=0; EXPECTED_LZ4=0 ;;
  fpk-mglru) EXPECTED_MGLRU=1; EXPECTED_LZ4=0 ;;
  fpk-performance) EXPECTED_MGLRU=1; EXPECTED_LZ4=1 ;;
esac
grep -qx "fpk_mglru_requested=$EXPECTED_MGLRU" "$DIST/source.txt" || {
  echo "ERROR: MGLRU build metadata does not match selected package variant" >&2; exit 1;
}
grep -qx "fpk_zram_lz4_requested=$EXPECTED_LZ4" "$DIST/source.txt" || {
  echo "ERROR: ZRAM LZ4 build metadata does not match selected package variant" >&2; exit 1;
}
if [[ "$EXPECTED_MGLRU" == "1" ]]; then
  grep -qx 'fpk_mglru_enabled=y' "$DIST/source.txt" || {
    echo "ERROR: MGLRU is not enabled in build metadata" >&2; exit 1;
  }
fi
if [[ "$EXPECTED_LZ4" == "1" ]]; then
  grep -qx 'fpk_zram_default=lz4' "$DIST/source.txt" || {
    echo "ERROR: ZRAM LZ4 is not selected in build metadata" >&2; exit 1;
  }
fi

for file in Image s5e8835.dtb .config source.txt SHA256SUMS; do
  [[ -s "$DIST/$file" ]] || { echo "ERROR: missing or empty build output: $file" >&2; exit 1; }
done
(cd "$DIST" && sha256sum --strict --check SHA256SUMS)
[[ "$(od -An -tx1 -j56 -N4 "$DIST/Image" | tr -d ' \n')" == "41524d64" ]] || {
  echo "ERROR: Image is not a valid ARM64 Image header" >&2; exit 1;
}
[[ "$(od -An -tx1 -N4 "$DIST/s5e8835.dtb" | tr -d ' \n')" == "d00dfeed" ]] || {
  echo "ERROR: s5e8835.dtb does not have a valid FDT header" >&2; exit 1;
}
grep -qx "android=$ANDROID" "$DIST/source.txt" || { echo "ERROR: Android source mismatch" >&2; exit 1; }
grep -qx 'fpk=1' "$DIST/source.txt" || { echo "ERROR: this package requires FPK enabled" >&2; exit 1; }
grep -qx 'ksu=0' "$DIST/source.txt" || { echo "ERROR: this package must be built without KernelSU" >&2; exit 1; }
grep -qx 'root_engine=clean' "$DIST/source.txt" || { echo "ERROR: this package requires the validated Clean root engine" >&2; exit 1; }
grep -Eq '^susfs=(0|1)
grep -qx 'CONFIG_FPK_CPU=y' "$DIST/.config" || { echo "ERROR: FPK_CPU is not enabled" >&2; exit 1; }
! grep -qx 'CONFIG_KSU=y' "$DIST/.config" || { echo "ERROR: KSU must remain disabled" >&2; exit 1; }

AK3_COMMIT=41f04bdb4ee30a44e429c2c1131d5e8bb32b15f1
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
AK3="$TMP/AnyKernel3"
git init -q "$AK3"
git -C "$AK3" remote add origin https://github.com/osm0sis/AnyKernel3.git
git -C "$AK3" fetch -q --depth 1 origin "$AK3_COMMIT"
git -C "$AK3" checkout -q --detach FETCH_HEAD
[[ -s "$AK3/tools/ak3-core.sh" && -s "$AK3/META-INF/com/google/android/update-binary" ]] || {
  echo "ERROR: pinned AnyKernel3 checkout is incomplete" >&2; exit 1;
}
rm -rf "$AK3/.git"
rm -f "$AK3/README.md" "$AK3/.gitignore"

cat > "$AK3/anykernel.sh" <<'AK3'
#!/sbin/sh
# AnyKernel3 installer for ChristyKernel / FPK — Samsung Galaxy A35 5G.
properties() { '
kernel.string=ChristyKernel FPK for Samsung Galaxy A35 5G
do.devicecheck=1
do.modules=0
do.systemless=0
do.cleanup=1
do.cleanuponabort=0
device.name1=a35x
device.name2=SM-A356E
device.name3=a35
supported.versions=
supported.patchlevels=
supported.vendorpatchlevels=
'; }

# The A35 is not an A/B device. AnyKernel repacks the currently installed
# boot image, preserving its ramdisk/header and replacing only kernel + DTB.
BLOCK=/dev/block/by-name/boot;
IS_SLOT_DEVICE=0;
RAMDISK_COMPRESSION=auto;
PATCH_VBMETA_FLAG=0;

. tools/ak3-core.sh;

dump_boot;
write_boot;
AK3

cp "$DIST/Image" "$AK3/Image"
cp "$DIST/s5e8835.dtb" "$AK3/dtb"
cat > "$AK3/FPK-INSTALL-INFO.txt" <<INFO
ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)
Android source family: $ANDROID
Variant: $VARIANT
KernelSU: disabled
SUSFS: $(sed -n 's/^susfs=//p' "$DIST/source.txt")
SUSFS status: $(sed -n 's/^susfs_status=//p' "$DIST/source.txt")
SUSFS patches: $(sed -n 's/^susfs_patch_count=//p' "$DIST/source.txt")
Root engine: clean
AnyKernel3 base commit: $AK3_COMMIT

This recovery ZIP targets the boot partition only. It replaces the kernel and
the boot image DTB while preserving the boot image's existing ramdisk/header.
It does not flash vbmeta, vendor_boot, dtbo, modem, or firmware partitions.

Device checks: a35x / SM-A356E / a35.
Only install on the matching Galaxy A35 5G after confirming the installed
firmware/bootloader compatibility and keeping a stock boot image for rollback.
INFO
(
  cd "$AK3"
  find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS
  zip -qr9 "$OUTPUT" .
)
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
unzip -tq "$OUTPUT"
unzip -Z1 "$OUTPUT" | grep -Fxq 'anykernel.sh'
unzip -Z1 "$OUTPUT" | grep -Fxq 'Image'
unzip -Z1 "$OUTPUT" | grep -Fxq 'dtb'
unzip -Z1 "$OUTPUT" | grep -Fxq 'tools/ak3-core.sh'
echo "Flashable AnyKernel3 ZIP created: $OUTPUT"
echo "SHA-256: $(awk '{print $1}' "$OUTPUT.sha256")"
 "$DIST/source.txt" || { echo "ERROR: missing SUSFS selection metadata" >&2; exit 1; }
grep -Eq '^susfs_status=(disabled|patches_applied)
grep -qx 'CONFIG_FPK_CPU=y' "$DIST/.config" || { echo "ERROR: FPK_CPU is not enabled" >&2; exit 1; }
! grep -qx 'CONFIG_KSU=y' "$DIST/.config" || { echo "ERROR: KSU must remain disabled" >&2; exit 1; }

AK3_COMMIT=41f04bdb4ee30a44e429c2c1131d5e8bb32b15f1
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
AK3="$TMP/AnyKernel3"
git init -q "$AK3"
git -C "$AK3" remote add origin https://github.com/osm0sis/AnyKernel3.git
git -C "$AK3" fetch -q --depth 1 origin "$AK3_COMMIT"
git -C "$AK3" checkout -q --detach FETCH_HEAD
[[ -s "$AK3/tools/ak3-core.sh" && -s "$AK3/META-INF/com/google/android/update-binary" ]] || {
  echo "ERROR: pinned AnyKernel3 checkout is incomplete" >&2; exit 1;
}
rm -rf "$AK3/.git"
rm -f "$AK3/README.md" "$AK3/.gitignore"

cat > "$AK3/anykernel.sh" <<'AK3'
#!/sbin/sh
# AnyKernel3 installer for ChristyKernel / FPK — Samsung Galaxy A35 5G.
properties() { '
kernel.string=ChristyKernel FPK for Samsung Galaxy A35 5G
do.devicecheck=1
do.modules=0
do.systemless=0
do.cleanup=1
do.cleanuponabort=0
device.name1=a35x
device.name2=SM-A356E
device.name3=a35
supported.versions=
supported.patchlevels=
supported.vendorpatchlevels=
'; }

# The A35 is not an A/B device. AnyKernel repacks the currently installed
# boot image, preserving its ramdisk/header and replacing only kernel + DTB.
BLOCK=/dev/block/by-name/boot;
IS_SLOT_DEVICE=0;
RAMDISK_COMPRESSION=auto;
PATCH_VBMETA_FLAG=0;

. tools/ak3-core.sh;

dump_boot;
write_boot;
AK3

cp "$DIST/Image" "$AK3/Image"
cp "$DIST/s5e8835.dtb" "$AK3/dtb"
cat > "$AK3/FPK-INSTALL-INFO.txt" <<INFO
ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)
Android source family: $ANDROID
Variant: $VARIANT
KernelSU: disabled
AnyKernel3 base commit: $AK3_COMMIT

This recovery ZIP targets the boot partition only. It replaces the kernel and
the boot image DTB while preserving the boot image's existing ramdisk/header.
It does not flash vbmeta, vendor_boot, dtbo, modem, or firmware partitions.

Device checks: a35x / SM-A356E / a35.
Only install on the matching Galaxy A35 5G after confirming the installed
firmware/bootloader compatibility and keeping a stock boot image for rollback.
INFO
(
  cd "$AK3"
  find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS
  zip -qr9 "$OUTPUT" .
)
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
unzip -tq "$OUTPUT"
unzip -Z1 "$OUTPUT" | grep -Fxq 'anykernel.sh'
unzip -Z1 "$OUTPUT" | grep -Fxq 'Image'
unzip -Z1 "$OUTPUT" | grep -Fxq 'dtb'
unzip -Z1 "$OUTPUT" | grep -Fxq 'tools/ak3-core.sh'
echo "Flashable AnyKernel3 ZIP created: $OUTPUT"
echo "SHA-256: $(awk '{print $1}' "$OUTPUT.sha256")"
 "$DIST/source.txt" || { echo "ERROR: invalid SUSFS integration status" >&2; exit 1; }
grep -Eq '^susfs_patch_count=[0-9]+
grep -qx 'CONFIG_FPK_CPU=y' "$DIST/.config" || { echo "ERROR: FPK_CPU is not enabled" >&2; exit 1; }
! grep -qx 'CONFIG_KSU=y' "$DIST/.config" || { echo "ERROR: KSU must remain disabled" >&2; exit 1; }

AK3_COMMIT=41f04bdb4ee30a44e429c2c1131d5e8bb32b15f1
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
AK3="$TMP/AnyKernel3"
git init -q "$AK3"
git -C "$AK3" remote add origin https://github.com/osm0sis/AnyKernel3.git
git -C "$AK3" fetch -q --depth 1 origin "$AK3_COMMIT"
git -C "$AK3" checkout -q --detach FETCH_HEAD
[[ -s "$AK3/tools/ak3-core.sh" && -s "$AK3/META-INF/com/google/android/update-binary" ]] || {
  echo "ERROR: pinned AnyKernel3 checkout is incomplete" >&2; exit 1;
}
rm -rf "$AK3/.git"
rm -f "$AK3/README.md" "$AK3/.gitignore"

cat > "$AK3/anykernel.sh" <<'AK3'
#!/sbin/sh
# AnyKernel3 installer for ChristyKernel / FPK — Samsung Galaxy A35 5G.
properties() { '
kernel.string=ChristyKernel FPK for Samsung Galaxy A35 5G
do.devicecheck=1
do.modules=0
do.systemless=0
do.cleanup=1
do.cleanuponabort=0
device.name1=a35x
device.name2=SM-A356E
device.name3=a35
supported.versions=
supported.patchlevels=
supported.vendorpatchlevels=
'; }

# The A35 is not an A/B device. AnyKernel repacks the currently installed
# boot image, preserving its ramdisk/header and replacing only kernel + DTB.
BLOCK=/dev/block/by-name/boot;
IS_SLOT_DEVICE=0;
RAMDISK_COMPRESSION=auto;
PATCH_VBMETA_FLAG=0;

. tools/ak3-core.sh;

dump_boot;
write_boot;
AK3

cp "$DIST/Image" "$AK3/Image"
cp "$DIST/s5e8835.dtb" "$AK3/dtb"
cat > "$AK3/FPK-INSTALL-INFO.txt" <<INFO
ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)
Android source family: $ANDROID
Variant: $VARIANT
KernelSU: disabled
AnyKernel3 base commit: $AK3_COMMIT

This recovery ZIP targets the boot partition only. It replaces the kernel and
the boot image DTB while preserving the boot image's existing ramdisk/header.
It does not flash vbmeta, vendor_boot, dtbo, modem, or firmware partitions.

Device checks: a35x / SM-A356E / a35.
Only install on the matching Galaxy A35 5G after confirming the installed
firmware/bootloader compatibility and keeping a stock boot image for rollback.
INFO
(
  cd "$AK3"
  find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS
  zip -qr9 "$OUTPUT" .
)
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
unzip -tq "$OUTPUT"
unzip -Z1 "$OUTPUT" | grep -Fxq 'anykernel.sh'
unzip -Z1 "$OUTPUT" | grep -Fxq 'Image'
unzip -Z1 "$OUTPUT" | grep -Fxq 'dtb'
unzip -Z1 "$OUTPUT" | grep -Fxq 'tools/ak3-core.sh'
echo "Flashable AnyKernel3 ZIP created: $OUTPUT"
echo "SHA-256: $(awk '{print $1}' "$OUTPUT.sha256")"
 "$DIST/source.txt" || { echo "ERROR: missing SUSFS patch count" >&2; exit 1; }

grep -qx 'CONFIG_FPK_CPU=y' "$DIST/.config" || { echo "ERROR: FPK_CPU is not enabled" >&2; exit 1; }
! grep -qx 'CONFIG_KSU=y' "$DIST/.config" || { echo "ERROR: KSU must remain disabled" >&2; exit 1; }

AK3_COMMIT=41f04bdb4ee30a44e429c2c1131d5e8bb32b15f1
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
AK3="$TMP/AnyKernel3"
git init -q "$AK3"
git -C "$AK3" remote add origin https://github.com/osm0sis/AnyKernel3.git
git -C "$AK3" fetch -q --depth 1 origin "$AK3_COMMIT"
git -C "$AK3" checkout -q --detach FETCH_HEAD
[[ -s "$AK3/tools/ak3-core.sh" && -s "$AK3/META-INF/com/google/android/update-binary" ]] || {
  echo "ERROR: pinned AnyKernel3 checkout is incomplete" >&2; exit 1;
}
rm -rf "$AK3/.git"
rm -f "$AK3/README.md" "$AK3/.gitignore"

cat > "$AK3/anykernel.sh" <<'AK3'
#!/sbin/sh
# AnyKernel3 installer for ChristyKernel / FPK — Samsung Galaxy A35 5G.
properties() { '
kernel.string=ChristyKernel FPK for Samsung Galaxy A35 5G
do.devicecheck=1
do.modules=0
do.systemless=0
do.cleanup=1
do.cleanuponabort=0
device.name1=a35x
device.name2=SM-A356E
device.name3=a35
supported.versions=
supported.patchlevels=
supported.vendorpatchlevels=
'; }

# The A35 is not an A/B device. AnyKernel repacks the currently installed
# boot image, preserving its ramdisk/header and replacing only kernel + DTB.
BLOCK=/dev/block/by-name/boot;
IS_SLOT_DEVICE=0;
RAMDISK_COMPRESSION=auto;
PATCH_VBMETA_FLAG=0;

. tools/ak3-core.sh;

dump_boot;
write_boot;
AK3

cp "$DIST/Image" "$AK3/Image"
cp "$DIST/s5e8835.dtb" "$AK3/dtb"
cat > "$AK3/FPK-INSTALL-INFO.txt" <<INFO
ChristyKernel / FPK — Samsung Galaxy A35 5G (SM-A356E)
Android source family: $ANDROID
Variant: $VARIANT
KernelSU: disabled
AnyKernel3 base commit: $AK3_COMMIT

This recovery ZIP targets the boot partition only. It replaces the kernel and
the boot image DTB while preserving the boot image's existing ramdisk/header.
It does not flash vbmeta, vendor_boot, dtbo, modem, or firmware partitions.

Device checks: a35x / SM-A356E / a35.
Only install on the matching Galaxy A35 5G after confirming the installed
firmware/bootloader compatibility and keeping a stock boot image for rollback.
INFO
(
  cd "$AK3"
  find . -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS
  zip -qr9 "$OUTPUT" .
)
sha256sum "$OUTPUT" > "$OUTPUT.sha256"
unzip -tq "$OUTPUT"
unzip -Z1 "$OUTPUT" | grep -Fxq 'anykernel.sh'
unzip -Z1 "$OUTPUT" | grep -Fxq 'Image'
unzip -Z1 "$OUTPUT" | grep -Fxq 'dtb'
unzip -Z1 "$OUTPUT" | grep -Fxq 'tools/ak3-core.sh'
echo "Flashable AnyKernel3 ZIP created: $OUTPUT"
echo "SHA-256: $(awk '{print $1}' "$OUTPUT.sha256")"
