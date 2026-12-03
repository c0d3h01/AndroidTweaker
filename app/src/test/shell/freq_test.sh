#!/bin/sh
# Per-cluster frequency targets, write ordering, stock snapshot and restore,
# against a fixture shaped like a 3-cluster phone. Never touches the host.
set -eu
engine=$(cd app/src/main/assets/tweaker && pwd -P)
fixture=$(mktemp -d)
trap 'rm -rf "$fixture"' EXIT
cpu="$fixture/sys/devices/system/cpu"

cluster() { # policy cpus min max "table" current-min current-max
  d="$cpu/cpufreq/policy$1"
  mkdir -p "$d"
  echo "$3" > "$d/cpuinfo_min_freq"
  echo "$4" > "$d/cpuinfo_max_freq"
  echo "$5" > "$d/scaling_available_frequencies"
  echo "$6" > "$d/scaling_min_freq"
  echo "$7" > "$d/scaling_max_freq"
  for c in $2; do
    mkdir -p "$cpu/cpu$c"
    ln -s "../cpufreq/policy$1" "$cpu/cpu$c/cpufreq"
  done
}
cluster 0 "0 1 2 3" 300000 1800000 "300000 600000 900000 1200000 1500000 1800000" 300000 1800000
cluster 4 "4 5 6" 400000 2400000 "400000 800000 1200000 1600000 2000000 2400000" 400000 2400000
cluster 7 "7" 600000 3000000 "600000 1200000 1800000 2400000 3000000" 600000 3000000

MODDIR="$fixture/engine"
mkdir -p "$MODDIR/custom"
SYSFS_ROOT=$fixture
. "$engine/core/common.sh"
. "$engine/core/freq.sh"
log() { :; }
STOCK_SNAPSHOT="$MODDIR/custom/stock.snapshot"

check() {
  v=$(cat "$cpu/cpufreq/policy$1/$2")
  [ "$v" = "$3" ] || { echo "policy$1 $2: expected $3, got $v" >&2; exit 1; }
}

# Performance: floor at 30% of each cluster's own range, snapped down; max untouched.
apply_cpu_bounds 30 100
check 0 scaling_min_freq 600000   # 300k + 30% of 1.5M = 750k -> 600k step
check 4 scaling_min_freq 800000   # 400k + 600k = 1.0M -> 800k
check 7 scaling_min_freq 1200000  # 600k + 720k = 1.32M -> 1.2M
check 7 scaling_max_freq 3000000

# Battery: each cluster capped near 70% of its own max (not a shared absolute value).
TW_WRITTEN=0
apply_cpu_bounds 0 70
check 0 scaling_max_freq 1200000  # 1.26M -> 1.2M
check 4 scaling_max_freq 1600000  # 1.68M -> 1.6M
check 7 scaling_max_freq 1800000  # 2.1M -> 1.8M
check 0 scaling_min_freq 300000

# App ceiling is a percent of each cluster's maximum.
CPU_CEILING_PCT=50
apply_cpu_bounds 0 100
check 4 scaling_max_freq 1200000
check 7 scaling_max_freq 1200000
unset CPU_CEILING_PCT

# Raising the floor above the current max writes the max first (kernel rejects min > max).
apply_cpu_bounds 90 100
check 7 scaling_min_freq 2400000
check 7 scaling_max_freq 3000000

# Boost map uses each CPU's own table.
map=$(cpu_boost_map 60)
case "$map" in *"0:1200000"*"4:1600000"*"7:1800000") ;; *) echo "unexpected boost map: $map" >&2; exit 1 ;; esac

# Input boost: little and big clusters each get a step from their own table.
[ "$(cluster_freq first 60)" = 1200000 ] || { echo "little boost wrong" >&2; exit 1; }
[ "$(cluster_freq last 60)" = 1800000 ] || { echo "big boost wrong" >&2; exit 1; }

# The snapshot kept the first value seen per node, and restore puts it back.
grep -q "policy7/scaling_max_freq	3000000" "$STOCK_SNAPSHOT"
grep -q "policy0/scaling_min_freq	300000" "$STOCK_SNAPSHOT"
summary=$(restore_stock)
check 0 scaling_min_freq 300000
check 0 scaling_max_freq 1800000
check 7 scaling_min_freq 600000
check 7 scaling_max_freq 3000000
[ ! -e "$STOCK_SNAPSHOT" ] || { echo "snapshot not cleared" >&2; exit 1; }
case "$summary" in *"summary: written="*) ;; *) echo "missing summary: $summary" >&2; exit 1 ;; esac

# Selector nodes ("a [b] c") restore to the bracketed choice.
mkdir -p "$fixture/block"
echo "mq-deadline [kyber] none" > "$fixture/block/scheduler"
printf '%s\t%s\n' "$fixture/block/scheduler" "[mq-deadline] kyber none" > "$STOCK_SNAPSHOT"
restore_stock > /dev/null
[ "$(cat "$fixture/block/scheduler")" = "mq-deadline" ] || { echo "selector restore failed" >&2; exit 1; }

echo 'Frequency targets and stock restore OK'
