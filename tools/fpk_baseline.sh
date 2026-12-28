#!/usr/bin/env bash
# Read-only diagnostic collection for the SM-A356E. Does not change settings.
set -u

echo "== device =="
for prop in ro.product.model ro.build.display.id ro.boot.bootloader ro.build.version.release ro.build.version.sdk; do
  printf '%s=' "$prop"
  getprop "$prop" 2>/dev/null || true
done

echo "== kernel =="
uname -a 2>/dev/null || true

echo "== cpu policies =="
for dir in /sys/devices/system/cpu/cpufreq/policy*; do
  [[ -d "$dir" ]] || continue
  echo "-- $dir"
  for file in related_cpus scaling_available_frequencies cpuinfo_min_freq cpuinfo_max_freq scaling_min_freq scaling_max_freq scaling_governor; do
    if [[ -r "$dir/$file" ]]; then
      printf '%s: ' "$file"
      cat "$dir/$file"
    fi
  done
done

echo "== fpk =="
for file in /sys/kernel/fpk/profile /sys/kernel/fpk/capabilities; do
  if [[ -r "$file" ]]; then
    echo "-- $file"
    cat "$file"
  else
    echo "-- $file: unavailable"
  fi
done

echo "== gpu =="
for file in gpu_freq_table gpu_clock gpu_min_clock gpu_max_clock; do
  path="/sys/kernel/gpu/$file"
  if [[ -r "$path" ]]; then
    printf '%s: ' "$file"
    cat "$path"
  fi
done

echo "== thermal =="
for zone in /sys/class/thermal/thermal_zone*; do
  [[ -r "$zone/temp" ]] || continue
  type=$(cat "$zone/type" 2>/dev/null || echo unknown)
  temp=$(cat "$zone/temp" 2>/dev/null || echo unknown)
  echo "$type $temp"
done

echo "== battery =="
dumpsys battery 2>/dev/null || true
