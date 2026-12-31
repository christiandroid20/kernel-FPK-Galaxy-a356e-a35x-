#!/usr/bin/env bash
# Read-only performance/efficiency baseline for Samsung Galaxy A35 (SM-A356E).
# This script only reads properties, procfs and sysfs; it never writes tuning nodes.
set -u
export LC_ALL=C

section() { printf '\n========== %s ==========\n' "$1"; }
read_node() {
  local label="$1" path="$2" max_lines="${3:-20}"
  [[ -r "$path" ]] || return 0
  printf -- '-- %s (%s) --\n' "$label" "$path"
  sed -n "1,${max_lines}p" "$path" 2>/dev/null || true
}
get_prop() {
  local key="$1"
  if command -v getprop >/dev/null 2>&1; then
    printf '%s=' "$key"; getprop "$key" 2>/dev/null || true
  fi
}

section "DEVICE / FIRMWARE"
for prop in ro.product.model ro.product.device ro.build.display.id ro.build.fingerprint \
            ro.boot.bootloader ro.build.version.release ro.build.version.sdk \
            ro.opengles.version ro.hardware.egl ro.hardware.vulkan; do
  get_prop "$prop"
done

section "KERNEL"
uname -a 2>/dev/null || true
read_node "kernel cmdline" /proc/cmdline 1
read_node "kernel version" /proc/version 1

section "CPU FREQUENCY POLICIES"
for dir in /sys/devices/system/cpu/cpufreq/policy*; do
  [[ -d "$dir" ]] || continue
  echo "-- $dir"
  for file in related_cpus affected_cpus scaling_available_frequencies \
              cpuinfo_min_freq cpuinfo_max_freq scaling_min_freq scaling_max_freq \
              scaling_cur_freq scaling_governor energy_performance_preference; do
    read_node "$file" "$dir/$file" 3
  done
  read_node "time_in_state" "$dir/stats/time_in_state" 24
done

section "CPU IDLE / SCHEDULER"
for dir in /sys/devices/system/cpu/cpu[0-9]*/cpuidle; do
  [[ -d "$dir" ]] || continue
  for state in "$dir"/state*; do
    [[ -d "$state" ]] || continue
    echo "-- $state"
    for file in name desc latency residency usage time disable; do
      read_node "$file" "$state/$file" 2
    done
  done
done
for file in /proc/sys/kernel/sched_autogroup_enabled \
            /proc/sys/kernel/sched_child_runs_first \
            /proc/sys/kernel/sched_latency_ns \
            /proc/sys/kernel/sched_min_granularity_ns \
            /proc/sys/kernel/sched_wakeup_granularity_ns \
            /proc/sys/kernel/sched_tunable_scaling; do
  read_node "$file" "$file" 2
done
read_node "schedstat" /proc/schedstat 20
read_node "cpu pressure" /proc/pressure/cpu 5

section "GPU / DEVFREQ / MALI"
for dir in /sys/class/devfreq/*; do
  [[ -d "$dir" ]] || continue
  echo "-- $dir"
  for file in name governor cur_freq available_frequencies min_freq max_freq \
              trans_stat load busy_time total_time polling_interval; do
    read_node "$file" "$dir/$file" 12
  done
done
for root in /sys/kernel/gpu /sys/class/misc/mali0/device \
            /sys/devices/platform/11800000.mali \
            /sys/devices/platform/14ac0000.mali; do
  [[ -d "$root" ]] || continue
  echo "-- $root"
  for file in gpu_freq_table gpu_clock gpu_freq gpu_min_clock gpu_max_clock \
              clock cur_freq min_freq max_freq utilization gpu_utilization; do
    read_node "$file" "$root/$file" 12
  done
  for sub in "$root"/devfreq/* "$root"/*devfreq*; do
    [[ -d "$sub" ]] || continue
    echo "-- $sub"
    for file in name governor cur_freq available_frequencies min_freq max_freq trans_stat; do
      read_node "$file" "$sub/$file" 12
    done
  done
done

section "THERMAL ZONES / COOLING"
for zone in /sys/class/thermal/thermal_zone*; do
  [[ -d "$zone" ]] || continue
  echo "-- $zone"
  for file in type temp mode policy; do
    read_node "$file" "$zone/$file" 2
  done
  for trip in "$zone"/trip_point_*_temp "$zone"/trip_point_*_type; do
    [[ -r "$trip" ]] && read_node "$(basename "$trip")" "$trip" 2
  done
done
for cool in /sys/class/thermal/cooling_device*; do
  [[ -d "$cool" ]] || continue
  echo "-- $cool"
  for file in type cur_state max_state; do
    read_node "$file" "$cool/$file" 2
  done
done

section "MEMORY / ZRAM / PRESSURE"
read_node "meminfo" /proc/meminfo 32
read_node "vmstat" /proc/vmstat 40
read_node "memory pressure" /proc/pressure/memory 5
for zram in /sys/block/zram*; do
  [[ -d "$zram" ]] || continue
  echo "-- $zram"
  for file in disksize mm_stat io_stat stat backing_dev comp_algorithm max_comp_streams; do
    read_node "$file" "$zram/$file" 8
  done
done

section "STORAGE QUEUES"
for block in /sys/block/*; do
  [[ -d "$block/queue" ]] || continue
  echo "-- $block"
  for file in scheduler read_ahead_kb nr_requests rotational io_poll io_poll_delay; do
    read_node "$file" "$block/queue/$file" 3
  done
done
read_node "mounted filesystems" /proc/mounts 80
read_node "I/O pressure" /proc/pressure/io 5

section "BATTERY / POWER"
for file in capacity status voltage_now current_now temp charge_counter charge_full; do
  read_node "$file" "/sys/class/power_supply/battery/$file" 3
done
if command -v dumpsys >/dev/null 2>&1; then
  dumpsys battery 2>/dev/null || true
fi

section "FPK INTERFACES"
for file in /sys/kernel/fpk/profile /sys/kernel/fpk/capabilities; do
  read_node "$file" "$file" 60
done

printf '\nBaseline completed. No sysfs/procfs values were changed.\n'
