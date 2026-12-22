#!/bin/sh
# Per-cluster frequency targets, write ordering, stock snapshot and legacy-command rejection,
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
# Only Linux has a boot ID, so give the snapshot code a fixed one on every host.
cat() {
  case "$*" in
  /proc/sys/kernel/random/boot_id) echo 00000000-0000-4000-8000-000000000000 ;;
  *) command cat "$@" ;;
  esac
}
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

# A new boot starts a new baseline, and a second invocation keeps it.
(
  STOCK_SNAPSHOT="$fixture/kernel.snapshot"
  printf 'boot=old\nobsolete\tvalue\n' > "$STOCK_SNAPSHOT"
  prepare_stock_snapshot "$STOCK_SNAPSHOT"
  [ "$(wc -l < "$STOCK_SNAPSHOT")" -eq 1 ]
  remember_stock "$cpu/cpufreq/policy7/scaling_min_freq" 2400000
  prepare_stock_snapshot "$STOCK_SNAPSHOT"
  remember_stock "$cpu/cpufreq/policy7/scaling_min_freq" 600000
  [ "$(wc -l < "$STOCK_SNAPSHOT")" -eq 2 ]
  grep -q '2400000$' "$STOCK_SNAPSHOT"
)

# A failed snapshot write must leave the target untouched.
(
  STOCK_SNAPSHOT="$fixture/no-directory/kernel.snapshot"
  if write "$cpu/cpufreq/policy7/scaling_min_freq" 600000; then exit 1; fi
  check 7 scaling_min_freq 2400000
)
# Empty previous values are unavailable, even if the node exists.
: > "$fixture/empty"
if write "$fixture/empty" target; then exit 1; fi
[ ! -s "$fixture/empty" ]

# The legacy command must preserve live nodes and existing recovery data.
cp "$STOCK_SNAPSHOT" "$fixture/expected.snapshot"
cp -R "$engine/." "$MODDIR/"
if MODDIR="$MODDIR" sh "$engine/dispatcher.sh" stock restore > "$fixture/restore.log" 2>&1; then
  echo 'Legacy live restore unexpectedly succeeded' >&2
  exit 1
fi
grep -q 'Live stock restore is disabled' "$fixture/restore.log"
cmp "$STOCK_SNAPSHOT" "$fixture/expected.snapshot"
check 7 scaling_min_freq 2400000
check 7 scaling_max_freq 3000000
echo 'Frequency targets and disabled stock restore OK'
