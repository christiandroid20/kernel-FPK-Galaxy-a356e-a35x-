#!/usr/bin/env bash
# FPK A35: kernel Samsung stock + capa FPK opcional.
# Uso: FPK=0|1 KSU=0|1 FPK_MGLRU=0|1 FPK_ZRAM_LZ4=0|1 ./build.sh <Samsung_OpenSource.zip> <directorio_trabajo_vacio>
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "Uso: FPK=0|1 KSU=0|1 FPK_MGLRU=0|1 FPK_ZRAM_LZ4=0|1 $0 <fuente-SM-A356E.zip> <directorio-trabajo-vacio>" >&2
  exit 2
fi

ZIP=$(realpath "$1")
[[ -f "$ZIP" && -s "$ZIP" ]] || { echo "ERROR: archivo ZIP inexistente o vacío: $1" >&2; exit 2; }
# Materializar el listado evita SIGPIPE de unzip cuando grep -q termina pronto
# bajo pipefail (falso negativo en algunos ZIP grandes).
ZIP_ENTRIES=$(unzip -Z1 "$ZIP") || {
  echo "ERROR: no se pudo listar el ZIP de Samsung" >&2; exit 1;
}
if ! grep -Fxq 'Kernel.tar.gz' <<< "$ZIP_ENTRIES"; then
  echo "ERROR: el ZIP no contiene Kernel.tar.gz en la raíz" >&2
  exit 1
fi
W=$(realpath -m "$2")
HERE=$(dirname "$(realpath "$0")")
FPK=${FPK:-1}
KSU=${KSU:-0}
FPK_MGLRU=${FPK_MGLRU:-0}
FPK_ZRAM_LZ4=${FPK_ZRAM_LZ4:-0}
SUSFS=${SUSFS:-0}
case "$FPK" in 0|1) ;; *) echo "ERROR: FPK debe ser 0 o 1" >&2; exit 2;; esac
case "$KSU" in 0|1) ;; *) echo "ERROR: KSU debe ser 0 o 1" >&2; exit 2;; esac
case "$FPK_MGLRU" in 0|1) ;; *) echo "ERROR: FPK_MGLRU debe ser 0 o 1" >&2; exit 2;; esac
case "$FPK_ZRAM_LZ4" in 0|1) ;; *) echo "ERROR: FPK_ZRAM_LZ4 debe ser 0 o 1" >&2; exit 2;; esac
case "$SUSFS" in 0|1) ;; *) echo "ERROR: SUSFS debe ser 0 o 1" >&2; exit 2;; esac
if [[ "$FPK_ZRAM_LZ4" == "1" && "$FPK" != "1" ]]; then
  echo "ERROR: ZRAM LZ4 experimental requiere FPK=1" >&2
  exit 2
fi
if [[ "$FPK_MGLRU" == "1" && "$FPK" != "1" ]]; then
  echo "ERROR: MGLRU experimental requiere FPK=1" >&2
  exit 2
fi
if [[ "$KSU" == "1" && "$FPK" != "1" ]]; then
  echo "ERROR: KSU solo se permite en la variante FPK experimental" >&2
  exit 2
fi
if [[ "$KSU" == "1" && ! -s "$HERE/patches/ksu-sin-ocultamiento.patch" ]]; then
  echo "ERROR: falta el parche KSU auditado; KSU queda deshabilitado en esta integración." >&2
  exit 2
fi

KSU_COMMIT=020e3080723f0bbff49f823f577608240a615888
SRC_SHA=$(sha256sum "$ZIP" | awk '{print $1}')
case "$SRC_SHA" in
  15ea323edf870cee8f704767b41aefba7f0b30276b84ab49197c3003e0693f31) AND=15 ;;
  797b9a935634cd07ead5f22416ba3190d62d70450f42b5b234f2c3c3d6fb9751) AND=16 ;;
  cdc9f68317fa8a1814895449d8e305a74d822479a1383810dd3de48099cc188c) AND=17 ;;
  *) echo "ERROR: fuente Samsung desconocida (SHA-256: $SRC_SHA)" >&2; exit 1 ;;
esac
echo "Base detectada: Android $AND (SM-A356E)"
echo "Fuente SHA-256: $SRC_SHA"

[[ ! -e "$W/src" ]] || { echo "ERROR: usa un directorio de trabajo limpio: $W" >&2; exit 1; }
T=$W/src/toolchain
D=$W/dist
mkdir -p "$W/src" "$D/modules" "$D/dtbo"

unzip -q "$ZIP" Kernel.tar.gz -d "$W"
tar -xzf "$W/Kernel.tar.gz" -C "$W/src"

# Inventory the exact Samsung 5.15 filesystem/VFS API before any SUSFS port.
# This is read-only and deliberately does not apply generic GKI patches.
python3 "$HERE/tools/audit_susfs_compat.py" "$W/src" --android "$AND" \
  --output "$D/susfs-source-audit.json"

# Select the version-specific SUSFS patchset from the verified Samsung source SHA.
# SUSFS=0 writes a disabled report without changing source; SUSFS=1 fails closed
# until the selected patchset is fully ported, pinned and reviewed.
python3 "$HERE/tools/apply_susfs_patchset.py" \
  --android "$AND" --source-sha256 "$SRC_SHA" --source "$W/src" \
  --patch-root "$HERE/patches/susfs" --output "$D/susfs-integration-report.json" \
  --enabled "$SUSFS"

# Integrate the repository-owned, restricted Christy ISO interface into the
# extracted Samsung source. The stock source archive remains untouched.
python3 "$HERE/tools/integrate_christy_iso.py" "$W/src"

# Capture the exact Samsung Mali/DTS implementation before any compile-time changes.
# The report survives a later compiler failure through the workflow diagnostic upload.
python3 "$HERE/tools/audit_samsung_gpu.py" "$W/src" "$D/gpu-source-audit.txt"
python3 "$HERE/tools/audit_samsung_cpu.py" "$W/src" "$D/cpu-source-audit.txt"

fetch() {
  local repo=$1 ref=$2 dest=$3
  git init -q "$dest"
  git -C "$dest" fetch -q --depth 1 "https://android.googlesource.com/$repo" "$ref"
  git -C "$dest" checkout -q FETCH_HEAD
  printf '%s %s\n' "$repo" "$(git -C "$dest" rev-parse HEAD)" >> "$D/toolchain-commits.txt"
}

# Clang r450784d indicado por README_Kernel.txt de Samsung Android 15/16/17.
CLANG_REF=${CLANG_REF:-4bb6424cb1615af408ae80871131f4da8c4ddadf}
KBUILD_REF=${KBUILD_REF:-6be7c7a5fe1b68d5d0cf4b5942290a1be14d34f6}
BTOOLS_REF=${BTOOLS_REF:-f6813860e16b2fa1461a15e7b8a3127dfdee021a}
KBTOOLS_REF=${KBTOOLS_REF:-083e34d8c2c4239be4967172427268c267585951}
# El enlace build-tools/sysroot del repositorio kernel/build apunta a este prebuilt.
SYSROOT_REF=${SYSROOT_REF:-007101a451907c5369db5002ddf7b14dcefb7864}
G=https://android.googlesource.com
CL=$T/clang/host/linux-x86/clang-r450784d
mkdir -p "$CL"
curl -fL --retry 3 --retry-all-errors "$G/platform/prebuilts/clang/host/linux-x86/+archive/$CLANG_REF/clang-r450784d.tar.gz" | tar -xz -C "$CL"
printf 'clang-r450784d %s\n' "$CLANG_REF" > "$D/toolchain-commits.txt"
fetch kernel/build "$KBUILD_REF" "$T/build/kernel"
fetch platform/prebuilts/build-tools "$BTOOLS_REF" "$T/prebuilts/build-tools"
fetch kernel/prebuilts/build-tools "$KBTOOLS_REF" "$T/prebuilts/kernel-build-tools"
fetch platform/prebuilts/gcc/linux-x86/host/x86_64-linux-glibc2.17-4.8 \
  "$SYSROOT_REF" "$T/prebuilts/gcc/linux-x86/host/x86_64-linux-glibc2.17-4.8"

SYSROOT="$T/build/kernel/build-tools/sysroot"
EXPECTED_SYSROOT="$T/prebuilts/gcc/linux-x86/host/x86_64-linux-glibc2.17-4.8/sysroot"
for d in "$T/build/kernel/build-tools/path/linux-x86" \
         "$SYSROOT" \
         "$T/prebuilts/kernel-build-tools/linux-x86/include"; do
  [[ -d "$d" ]] || { echo "ERROR: falta componente oficial o enlace no resuelto: $d" >&2; exit 1; }
done
[[ "$(realpath "$SYSROOT")" == "$(realpath "$EXPECTED_SYSROOT")" ]] || {
  echo "ERROR: sysroot no apunta al prebuilt oficial esperado." >&2
  echo "Esperado: $EXPECTED_SYSROOT" >&2
  echo "Encontrado: $(realpath "$SYSROOT")" >&2
  exit 1
}
"$CL/bin/clang" --version | tee "$D/compiler.txt" | grep -q 'r450784d'

cd "$W/src"
ensure_kconfig_source() {
  local file="$1" source_line="$2"
  python3 - "$file" "$source_line" <<'PY'
import pathlib, sys
path = pathlib.Path(sys.argv[1])
line = sys.argv[2]
text = path.read_text(encoding="utf-8")
count = sum(1 for item in text.splitlines() if item.strip() == line)
if count > 1:
    raise SystemExit(f"ERROR: {line} aparece {count} veces en {path}")
if count == 0:
    path.write_text(text.rstrip() + "\n\n" + line + "\n", encoding="utf-8")
text = path.read_text(encoding="utf-8")
if sum(1 for item in text.splitlines() if item.strip() == line) != 1:
    raise SystemExit(f"ERROR: no se pudo asegurar una única declaración {line}")
PY
}

if [[ "$FPK" == "1" ]]; then
  install -d drivers/fpk
  cp -a "$HERE/kernel/fpk/." drivers/fpk/
  grep -qE '^[[:space:]]*obj-y[[:space:]]*\+=[[:space:]]*fpk/' drivers/Makefile ||
    printf '\nobj-y += fpk/\n' >> drivers/Makefile
  ensure_kconfig_source drivers/Kconfig 'source "drivers/fpk/Kconfig"'
fi

if [[ "$KSU" == "1" ]]; then
  git clone -q https://github.com/KernelSU-Next/KernelSU-Next KernelSU-Next
  git -C KernelSU-Next checkout -q "$KSU_COMMIT"
  [[ "$(git -C KernelSU-Next rev-list --count HEAD)" == "3769" ]] ||
    { echo "ERROR: historial KernelSU-Next inesperado" >&2; exit 1; }
  git -C KernelSU-Next apply "$HERE/patches/ksu-sin-ocultamiento.patch"
  ln -s ../KernelSU-Next/kernel drivers/kernelsu
  printf '\nobj-$(CONFIG_KSU) += kernelsu/\n' >> drivers/Makefile
  ensure_kconfig_source drivers/Kconfig 'source "drivers/kernelsu/Kconfig"'
fi

export PATH="$CL/bin:/usr/bin:$T/build/kernel/build-tools/path/linux-x86:$PATH"
KBT=$T/prebuilts/kernel-build-tools/linux-x86
# Las herramientas HOSTCC/HOSTLD (fixdep, DTC, scripts auxiliares) se ejecutan
# sobre Ubuntu, no dentro del sysroot de Android. Forzar --sysroot aquí mezcla
# headers glibc del prebuilt Android con los del runner y rompe yaml.h/timesize.h.
# El sysroot oficial se conserva y valida arriba para las herramientas Android,
# pero no se inyecta en las compilaciones de herramientas host.
[[ -r /usr/include/yaml.h ]] || { echo "ERROR: falta /usr/include/yaml.h; instala libyaml-dev" >&2; exit 1; }
[[ -r /usr/include/x86_64-linux-gnu/bits/timesize.h ]] || {
  echo "ERROR: faltan headers multiarch de glibc del runner (bits/timesize.h)" >&2
  exit 1
}
command -v pkg-config >/dev/null || { echo "ERROR: falta pkg-config" >&2; exit 1; }
pkg-config --exists yaml-0.1 || { echo "ERROR: pkg-config no encuentra yaml-0.1; revisa libyaml-dev" >&2; exit 1; }
export PKG_CONFIG=/usr/bin/pkg-config
# Las herramientas host deben ser binarios nativos de Ubuntu. No usar el
# Clang Android ni el sysroot Android para fixdep, scripts y utilidades host.
unset HOSTCFLAGS HOSTLDFLAGS HOSTCXXFLAGS KBUILD_HOSTCFLAGS KBUILD_HOSTLDFLAGS
unset HERMETIC_TOOLCHAIN
HOSTCC_BIN=/usr/bin/gcc
HOSTCXX_BIN=/usr/bin/g++
HOSTLD_BIN=/usr/bin/gcc
for tool in "$HOSTCC_BIN" "$HOSTCXX_BIN" "$HOSTLD_BIN"; do
  [[ -x "$tool" ]] || { echo "ERROR: falta herramienta host: $tool" >&2; exit 1; }
done
printf '#include <sys/types.h>\n#include <yaml.h>\nint main(void){return 0;}\n' |
  "$HOSTCC_BIN" -x c -fsyntax-only -
"$HOSTCC_BIN" --version | tee -a "$D/compiler.txt"
HOST_BUILD_ARGS=("HOSTCC=$HOSTCC_BIN" "HOSTCXX=$HOSTCXX_BIN" "HOSTLD=$HOSTLD_BIN")
export DTC_FLAGS="-@" PLATFORM_VERSION=13 ANDROID_MAJOR_VERSION=t LLVM=1 DEPMOD=depmod ARCH=arm64 TARGET_SOC=s5e8835
# La marca temporal debe ser real y local; SOURCE_DATE_EPOCH no debe fijarla.
unset SOURCE_DATE_EPOCH
if ! TZ=America/Mexico_City date '+%a %b %e %T %Z %Y' >/dev/null 2>&1; then
  echo "ERROR: el entorno no tiene la zona horaria America/Mexico_City" >&2
  exit 1
fi
export KBUILD_BUILD_TIMESTAMP="$(LC_ALL=C TZ=America/Mexico_City date '+%a %b %e %T %Z %Y')"
[[ -n "$KBUILD_BUILD_TIMESTAMP" ]] || { echo "ERROR: no se pudo generar KBUILD_BUILD_TIMESTAMP" >&2; exit 1; }
echo "KBUILD_BUILD_TIMESTAMP=$KBUILD_BUILD_TIMESTAMP"

# Validate Samsung's timestamp generator without mutating the downloaded source.
# Kernel identity is carried only by LOCALVERSION; uname -v keeps its dynamic timestamp.
python3 "$HERE/tools/verify_mkcompile.py" "$W/src/scripts/mkcompile_h"
export KBUILD_BUILD_USER="Ana Christy Vela" KBUILD_BUILD_HOST="ChristyGaming18"

PAHOLE_ARG=()
[[ -x "$KBT/bin/pahole" ]] && PAHOLE_ARG=(PAHOLE="$KBT/bin/pahole")
DTBOS=(
  samsung/a35x/a35x_mea_jv_w00_r00.dtbo
  samsung/a35x/a35x_mea_jv_w00_r03.dtbo
  samsung/a35x/a35x_mea_jv_w00_r05.dtbo
)

{
  set -x
  make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" s5e8835-a35xjvxx_defconfig

  ./scripts/config -e CHRISTY_NAMESPACE_ISO

  # Public kernel identity: preserve each Samsung source's own base kernel version
  # (A15/A16/A17 may differ) and append the same FPK signature.
  # The suffix is 52 characters; the final release must remain within Linux UTS_LEN=64.
  KERNEL_LOCALVERSION="-FPK-ChristyKernel-ChristyGaming18-christiandroid20"
  [[ "${#KERNEL_LOCALVERSION}" -eq 51 ]] || {
    echo "ERROR: longitud inesperada de LOCALVERSION (${#KERNEL_LOCALVERSION})." >&2
    exit 1
  }
  # Pass LOCALVERSION through the Kbuild environment rather than hard-coding
  # an Android-version-specific base such as 5.15.153 in the release check.
  # Keep CONFIG_LOCALVERSION empty to prevent duplicate suffixes.
  ./scripts/config --set-str LOCALVERSION ""
  ./scripts/config -d LOCALVERSION_AUTO
  export LOCALVERSION="$KERNEL_LOCALVERSION"

  # Keep Android filesystems available at the earliest mount stage.
  for fs in EXT4_FS F2FS_FS EROFS_FS; do
    ./scripts/config -e "$fs"
  done
  EROFS_ZIP_OPTION=0
  if [[ -f fs/erofs/Kconfig ]] && grep -Eq '^[[:space:]]*config[[:space:]]+EROFS_FS_ZIP([[:space:]]|$)' fs/erofs/Kconfig; then
    ./scripts/config -e EROFS_FS_ZIP
    EROFS_ZIP_OPTION=1
  fi
  make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" olddefconfig
  grep -qx 'CONFIG_CHRISTY_NAMESPACE_ISO=y' .config || {
    echo "ERROR: Christy ISO no quedó habilitado después de olddefconfig." >&2
    exit 1
  }

  # Optional A/B performance profile: enable Samsung's existing MGLRU backport
  # only when explicitly selected. No scheduler, GPU OPP, voltage or thermal
  # policy is changed by this switch.
  if [[ "$FPK_MGLRU" == "1" ]]; then
    grep -Eq '^[[:space:]]*config[[:space:]]+LRU_GEN_ENABLED([[:space:]]|$)' mm/Kconfig || {
      echo "ERROR: esta fuente no declara CONFIG_LRU_GEN_ENABLED; no se puede habilitar MGLRU con seguridad." >&2
      exit 1
    }
    grep -qx 'CONFIG_LRU_GEN=y' .config || {
      echo "ERROR: MGLRU no está disponible (CONFIG_LRU_GEN=y ausente)." >&2
      exit 1
    }
    ./scripts/config -e LRU_GEN_ENABLED
  fi

  # LZ4 is an opt-in ZRAM default only. Android init may override it at runtime;
  # keep the stock codec in the baseline and fail closed if Samsung removed it.
  if [[ "$FPK_ZRAM_LZ4" == "1" ]]; then
    grep -Eq '^[[:space:]]*config[[:space:]]+ZRAM_DEF_COMP_LZ4([[:space:]]|$)' drivers/block/zram/Kconfig || {
      echo "ERROR: esta fuente no declara CONFIG_ZRAM_DEF_COMP_LZ4." >&2
      exit 1
    }
    grep -qx 'CONFIG_ZRAM=y' .config || grep -qx 'CONFIG_ZRAM=m' .config || {
      echo "ERROR: ZRAM no está habilitado en esta fuente." >&2
      exit 1
    }
    grep -qx 'CONFIG_CRYPTO_LZ4=y' .config || {
      echo "ERROR: LZ4 no está disponible como soporte integrado (CONFIG_CRYPTO_LZ4=y)." >&2
      exit 1
    }
    ./scripts/config -e ZRAM_DEF_COMP_LZ4
  fi

  if [[ "$FPK_MGLRU" == "1" || "$FPK_ZRAM_LZ4" == "1" ]]; then
    make "${HOST_BUILD_ARGS[@]}" olddefconfig
  fi
  if [[ "$FPK_MGLRU" == "1" ]]; then
    grep -qx 'CONFIG_LRU_GEN_ENABLED=y' .config || {
      echo "ERROR: MGLRU no quedó habilitado después de olddefconfig." >&2
      exit 1
    }
  fi
  if [[ "$FPK_ZRAM_LZ4" == "1" ]]; then
    grep -qx 'CONFIG_ZRAM_DEF_COMP_LZ4=y' .config || {
      echo "ERROR: ZRAM LZ4 no quedó seleccionado después de olddefconfig." >&2
      exit 1
    }
    grep -qx 'CONFIG_ZRAM_DEF_COMP="lz4"' .config || {
      echo "ERROR: el algoritmo ZRAM predeterminado no quedó en lz4." >&2
      exit 1
    }
  fi

  for fs in EXT4_FS F2FS_FS EROFS_FS; do
    grep -qx "CONFIG_${fs}=y" .config || {
      echo "ERROR: CONFIG_${fs} debe quedar integrado (=y)." >&2
      exit 1
    }
  done
  if [[ "$EROFS_ZIP_OPTION" == "1" ]]; then
    grep -qx 'CONFIG_EROFS_FS_ZIP=y' .config || {
      echo "ERROR: EROFS ZIP está disponible pero no quedó habilitado." >&2
      exit 1
    }
  fi

  if [[ "$FPK" == "1" ]]; then
    ./scripts/config -e FPK_CPU
    make "${HOST_BUILD_ARGS[@]}" olddefconfig
  fi
  if [[ "$KSU" == "1" ]]; then
    ./scripts/config -e KSU
    make "${HOST_BUILD_ARGS[@]}" olddefconfig
  fi
  BASE_KERNEL_VERSION="$(make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" kernelversion)"
  [[ -n "$BASE_KERNEL_VERSION" ]] || {
    echo "ERROR: no se pudo detectar la versión base del kernel Samsung." >&2
    exit 1
  }
  grep -Fqx 'CONFIG_LOCALVERSION=""' .config || {
    echo "ERROR: CONFIG_LOCALVERSION no está vacío; se cancela para evitar una identidad duplicada." >&2
    grep '^CONFIG_LOCALVERSION' .config >&2 || true
    exit 1
  }
  EXPECTED_KERNEL_RELEASE="${BASE_KERNEL_VERSION}${KERNEL_LOCALVERSION}"
  ACTUAL_CONFIGURED_RELEASE="$(make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" kernelrelease)"
  [[ "$ACTUAL_CONFIGURED_RELEASE" == "$EXPECTED_KERNEL_RELEASE" ]] || {
    echo "ERROR: kernelrelease no coincide con la identidad FPK solicitada." >&2
    echo "Base Samsung detectada: $BASE_KERNEL_VERSION" >&2
    echo "Esperado: $EXPECTED_KERNEL_RELEASE" >&2
    echo "Obtenido: $ACTUAL_CONFIGURED_RELEASE" >&2
    echo "Comprueba LOCALVERSION y el .config de esta fuente." >&2
    exit 1
  }
  [[ "$EXPECTED_KERNEL_RELEASE" == *"-FPK-ChristyKernel-ChristyGaming18-christiandroid20" ]] || {
    echo "ERROR: falta el sufijo de identidad FPK: $EXPECTED_KERNEL_RELEASE" >&2
    exit 1
  }
  [[ "${#EXPECTED_KERNEL_RELEASE}" -le 64 ]] || {
    echo "ERROR: kernelrelease supera UTS_LEN=64 (${#EXPECTED_KERNEL_RELEASE})." >&2
    exit 1
  }
  make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" -j"$(nproc)"
  ACTUAL_KERNEL_RELEASE="$(cat include/config/kernel.release)"
  [[ "$ACTUAL_KERNEL_RELEASE" == "$EXPECTED_KERNEL_RELEASE" ]] || {
    echo "ERROR: kernel.release cambió durante la compilación." >&2
    echo "Esperado: $EXPECTED_KERNEL_RELEASE" >&2
    echo "Actual:   $ACTUAL_KERNEL_RELEASE" >&2
    exit 1
  }
  python3 - include/generated/compile.h "$KBUILD_BUILD_TIMESTAMP" <<'PY'
import pathlib, re, sys
path = pathlib.Path(sys.argv[1])
if not path.is_file():
    raise SystemExit("ERROR: falta include/generated/compile.h")
text = path.read_text(encoding="utf-8")
match = re.search(r'^#define UTS_VERSION "([^"]*)"$', text, re.M)
if not match:
    raise SystemExit("ERROR: compile.h no contiene UTS_VERSION")
value = match.group(1)
if "ChristyKernel" in value:
    raise SystemExit("ERROR: la firma del kernel debe aparecer en uname -r, no duplicada en uname -v.")
# Samsung's mkcompile_h builds UTS_VERSION with an unquoted echo.
# Shell word splitting collapses date's space-padded day (%e), e.g.
# "Jan  1" becomes "Jan 1". Compare against that exact normalized form
# without modifying Samsung's mkcompile_h or its timestamp generation.
expected_timestamp = " ".join(sys.argv[2].split())
if not value.endswith(expected_timestamp):
    raise SystemExit(
        "ERROR: UTS_VERSION no termina con el timestamp dinámico normalizado "
        f"({expected_timestamp!r}); valor obtenido: {value!r}."
    )
if len(value.encode("ascii")) > 64:
    raise SystemExit(f"ERROR: UTS_VERSION excede 64 bytes ({len(value)}).")
print("UTS_VERSION verificado:", value)
print("UTS_VERSION bytes:", len(value.encode("ascii")))
PY
  make "${HOST_BUILD_ARGS[@]}" "${PAHOLE_ARG[@]}" "${DTBOS[@]}"
  set +x
} 2>&1 | tee "$D/build.log"

# The build group is piped through tee, so its variables live in a subshell.
# Re-read kernel.release in the parent shell before writing source.txt.
ACTUAL_KERNEL_RELEASE="$(cat include/config/kernel.release)"
[[ -n "$ACTUAL_KERNEL_RELEASE" ]] || { echo "ERROR: kernel.release vacío tras compilar." >&2; exit 1; }

for s in UH RKP KDP_CRED CFI_CLANG LTO_CLANG_THIN SECURITY_SELINUX SECURITY_DEFEX PROCA FIVE; do
  grep -q "^CONFIG_$s=y" .config || { echo "ERROR: falta CONFIG_$s" >&2; exit 1; }
done
if [[ "$KSU" == "1" ]]; then
  grep -q '^CONFIG_KSU=y' .config || { echo "ERROR: KSU no quedó activo" >&2; exit 1; }
else
  ! grep -q '^CONFIG_KSU=' .config || { echo "ERROR: build stock/FPK contiene KSU" >&2; exit 1; }
fi
if [[ "$FPK" == "1" ]]; then
  grep -q '^CONFIG_FPK_CPU=y' .config || { echo "ERROR: FPK_CPU no quedó activo" >&2; exit 1; }
fi
if [[ "$FPK_MGLRU" == "1" ]]; then
  grep -qx 'CONFIG_LRU_GEN_ENABLED=y' .config || {
    echo "ERROR: la variante FPK requiere CONFIG_LRU_GEN_ENABLED=y." >&2
    exit 1
  }
fi
if [[ "$FPK_ZRAM_LZ4" == "1" ]]; then
  grep -qx 'CONFIG_ZRAM_DEF_COMP_LZ4=y' .config || {
    echo "ERROR: la variante FPK requiere CONFIG_ZRAM_DEF_COMP_LZ4=y." >&2
    exit 1
  }
fi

for fs in EXT4_FS F2FS_FS EROFS_FS; do
  grep -qx "CONFIG_${fs}=y" .config || {
    echo "ERROR: falta CONFIG_${fs}=y en el .config final." >&2
    exit 1
  }
done
if ! grep -Eq '^CONFIG_MALI_DDK_VALHALL_[A-Za-z0-9_]+=y$' .config; then
  echo "ERROR: falta el DDK Mali Valhall Samsung." >&2
  exit 1
fi

config_state() {
  local symbol="$1"
  if grep -qx "CONFIG_${symbol}=y" .config; then
    echo y
  elif grep -qx "CONFIG_${symbol}=m" .config; then
    echo m
  else
    echo n
  fi
}

MALI_DDK_CONFIG="$(grep -E '^CONFIG_MALI_DDK_VALHALL_[A-Za-z0-9_]+=y$' .config | cut -d= -f1 | paste -sd, -)"
MALI_KBASE_STATE="$(config_state MALI_MIDGARD)"
if [[ "$MALI_KBASE_STATE" != "y" && "$MALI_KBASE_STATE" != "m" ]]; then
  echo "ERROR: falta el driver Mali kbase/Midgard Samsung." >&2
  exit 1
fi

B=arch/arm64/boot
[[ -s "$B/Image" ]] || { echo "ERROR: falta Image" >&2; exit 1; }
[[ "$(od -An -c -j56 -N4 "$B/Image" | tr -d ' ')" == "ARMd" ]] ||
  { echo "ERROR: Image no es ARM64" >&2; exit 1; }
[[ -s "$B/dts/exynos/s5e8835.dtb" ]] || {
  echo "ERROR: falta el DTB principal s5e8835." >&2
  exit 1
}
for f in "${DTBOS[@]}"; do
  [[ -s "$B/dts/$f" ]] || { echo "ERROR: falta DTBO: $f" >&2; exit 1; }
done

while IFS= read -r -d '' module; do
  cp --parents "$module" "$D/modules/"
done < <(find . -path ./toolchain -prune -o -name '*.ko' -print0)
[[ -n "$(ls -A "$D/modules")" ]] || { echo "ERROR: no hay módulos" >&2; exit 1; }

cp "$B/Image" .config Module.symvers System.map include/generated/compile.h include/config/kernel.release "$D/"
cp "$B/dts/exynos/s5e8835.dtb" "$D/"
for f in "${DTBOS[@]}"; do
  cp "$B/dts/$f" "$D/dtbo/"
done

{
  printf 'mali_ddk=%s\n' "$MALI_DDK_CONFIG"
  printf 'mali_kbase=%s\n' "$MALI_KBASE_STATE"
  for symbol in INPUT_TOUCHSCREEN_TCLMV2 SEC_INPUT_BOOSTER SND_SOC_SAMSUNG_ABOX SND_SOC_SAMSUNG_EXYNOS8835_AUDIO THERMAL CPU_FREQ_THERMAL DEVFREQ_THERMAL GPU_THERMAL EXYNOS_THERMAL_V2 EXYNOS_ACPM_THERMAL CPU_FREQ_GOV_SCHEDUTIL UCLAMP_TASK ENERGY_MODEL CPU_IDLE SCHED_EMS LRU_GEN LRU_GEN_ENABLED ZRAM ZSMALLOC; do
    printf '%s=%s\n' "$symbol" "$(config_state "$symbol")"
  done
  for symbol in EXT4_FS F2FS_FS EROFS_FS EROFS_FS_ZIP; do
    printf '%s=%s\n' "$symbol" "$(config_state "$symbol")"
  done
  printf 'game_booster=Samsung_native_untouched\n'
  printf 'gpu_driver=Samsung_stock_unchanged\n'
  printf 'undervolt=unsupported\n'
} > "$D/native-stack.txt"

printf 'android=%s\nsource_sha256=%s\nfpk=%s\nfpk_mglru_requested=%s\nfpk_mglru_enabled=%s\nfpk_zram_lz4_requested=%s\nfpk_zram_default=%s\nksu=%s\nksu_commit=%s\nbuilder=%s\nbuild_host=%s\nkbuild_build_timestamp=%s\nkernel_release=%s\n' \
  "$AND" "$SRC_SHA" "$FPK" "$FPK_MGLRU" "$(config_state LRU_GEN_ENABLED)" "$FPK_ZRAM_LZ4" "$(sed -n 's/^CONFIG_ZRAM_DEF_COMP="\(.*\)"/\1/p' .config | head -n1)" "$KSU" "$([[ "$KSU" == "1" ]] && echo "$KSU_COMMIT" || echo "-")" \
  "Ana Christy Vela" "ChristyGaming18" "$KBUILD_BUILD_TIMESTAMP" "$ACTUAL_KERNEL_RELEASE" > "$D/source.txt"
grep -qx 'CONFIG_CHRISTY_NAMESPACE_ISO=y' .config || { echo "ERROR: Christy ISO no está activo en .config final." >&2; exit 1; }
printf 'christy_iso=y\n' >> "$D/source.txt"

# Bind the selected SUSFS mode to the actual integration report before any
# package is named or published. A selector value alone is not proof of integration.
python3 - "$D/susfs-integration-report.json" "$AND" "$SRC_SHA" "$SUSFS" <<'PY'
import json, pathlib, sys
report_path = pathlib.Path(sys.argv[1])
android, source_sha, enabled = sys.argv[2:]
report = json.loads(report_path.read_text(encoding="utf-8"))
if report.get("android") != android or report.get("source_archive_sha256") != source_sha:
    raise SystemExit("ERROR: SUSFS report source identity does not match this kernel build.")
if report.get("susfs_enabled") is not (enabled == "1"):
    raise SystemExit("ERROR: SUSFS report enabled flag differs from the requested build.")
patches = report.get("patches")
if not isinstance(patches, list):
    raise SystemExit("ERROR: SUSFS report has no valid patch list.")
if enabled == "0":
    if report.get("status") != "disabled" or patches:
        raise SystemExit("ERROR: SUSFS=0 must produce a disabled report with no applied patches.")
else:
    if report.get("status") != "patches_applied" or not patches:
        raise SystemExit("ERROR: SUSFS=1 requires a successfully applied, non-empty patchset.")
    if any(item.get("status") != "applied" for item in patches):
        raise SystemExit("ERROR: SUSFS report contains a patch that was not applied.")
status = report["status"]
with (pathlib.Path(sys.argv[1]).parent / "source.txt").open("a", encoding="utf-8") as stream:
    stream.write(f"susfs={enabled}\nsusfs_status={status}\nsusfs_patch_count={len(patches)}\n")
    stream.write("root_engine=" + ("kernelsu-next" if False else "clean") + "\n")
print(f"Build selection recorded: SUSFS={enabled} ({status}), patches={len(patches)}; root=clean")
PY

(cd "$D" && find . -type f ! -name SHA256SUMS -exec sha256sum {} + | sort -k2 > SHA256SUMS)
echo "Build completada. Artefactos de compilación en: $D"
echo "ATENCIÓN: los artefactos NO son instaladores flasheables."
