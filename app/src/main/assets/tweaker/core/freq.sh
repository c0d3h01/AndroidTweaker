#!/system/bin/sh
# core/freq.sh — per-cluster frequency targets.
#
# Every CPU policy (cluster) and the GPU have their own frequency table, so
# targets are computed per table and snapped to a step the hardware offers.
# A single absolute number taken from the fastest core and written to every
# cluster either clamps silently or pins little cores at their maximum.
#
#   floor  % of the cluster's range above its minimum (0 = stock minimum)
#   ceil   % of the cluster's maximum (100 = stock maximum)

is_num() {
  case "$1" in '' | *[!0-9]*) return 1 ;; esac
  return 0
}

# freq_table <dir/> [prefix] — sets FT_MIN, FT_MAX and FT_LIST (any order).
freq_table() {
  set -- "$1" "${2:-}"
  FT_MIN=$(cat "${1}${2}cpuinfo_min_freq" 2>/dev/null || cat "${1}${2}min_freq" 2>/dev/null || :)
  FT_MAX=$(cat "${1}${2}cpuinfo_max_freq" 2>/dev/null || cat "${1}${2}max_freq" 2>/dev/null || :)
  FT_LIST=$(cat "${1}${2}scaling_available_frequencies" 2>/dev/null || cat "${1}${2}available_frequencies" 2>/dev/null || :)
  if [ -n "$FT_LIST" ]; then
    # The table is authoritative when present.
    for _f in $FT_LIST; do
      is_num "$_f" || continue
      if ! is_num "$FT_MIN" || [ "$_f" -lt "$FT_MIN" ]; then FT_MIN=$_f; fi
      if ! is_num "$FT_MAX" || [ "$_f" -gt "$FT_MAX" ]; then FT_MAX=$_f; fi
    done
  fi
  is_num "$FT_MIN" || FT_MIN=""
  is_num "$FT_MAX" || FT_MAX=""
}

# snap_freq <target> — highest listed step <= target, else the lowest step.
snap_freq() {
  _best=""
  _low=""
  for _f in $FT_LIST; do
    is_num "$_f" || continue
    if [ "$_f" -le "$1" ] && { [ -z "$_best" ] || [ "$_f" -gt "$_best" ]; }; then _best=$_f; fi
    if [ -z "$_low" ] || [ "$_f" -lt "$_low" ]; then _low=$_f; fi
  done
  echo "${_best:-${_low:-$1}}"
}

freq_floor() {
  snap_freq $((FT_MIN + (FT_MAX - FT_MIN) * $1 / 100))
}

freq_ceil() {
  _c=$((FT_MAX * $1 / 100))
  [ "$_c" -lt "$FT_MIN" ] && _c=$FT_MIN
  snap_freq "$_c"
}

# clamp_freq <absolute> — a legacy absolute override, limited to this cluster.
clamp_freq() {
  _v=$1
  [ "$_v" -gt "$FT_MAX" ] && _v=$FT_MAX
  [ "$_v" -lt "$FT_MIN" ] && _v=$FT_MIN
  snap_freq "$_v"
}

cpu_policies() {
  _S=${SYSFS_ROOT:-}
  _found=""
  for _p in "$_S"/sys/devices/system/cpu/cpufreq/policy*/; do
    [ -e "${_p}scaling_max_freq" ] && _found="$_found $_p"
  done
  if [ -z "$_found" ]; then
    for _p in "$_S"/sys/devices/system/cpu/cpu[0-9]*/cpufreq/; do
      [ -e "${_p}scaling_max_freq" ] && _found="$_found $_p"
    done
  fi
  echo "$_found"
}

# apply_cpu_bounds <floor%> <ceil%> — per-cluster scaling_min/max.
# CPU_CEILING_PCT (app limit) replaces ceil; CPU_MIN_FREQ/CPU_MAX_FREQ are
# legacy absolute overrides, clamped and snapped per cluster.
apply_cpu_bounds() {
  for _p in $(cpu_policies); do
    freq_table "$_p"
    if [ -z "$FT_MAX" ]; then
      FT_MAX=${CPU_MAXFREQ:-}
      is_num "$FT_MAX" || continue
    fi
    [ -n "$FT_MIN" ] || FT_MIN=0
    _hi=$(freq_ceil "${CPU_CEILING_PCT:-$2}")
    if [ -z "${CPU_CEILING_PCT:-}" ] && is_num "${CPU_MAX_FREQ:-}"; then _hi=$(clamp_freq "$CPU_MAX_FREQ"); fi
    _lo=$(freq_floor "$1")
    if is_num "${CPU_MIN_FREQ:-}"; then _lo=$(clamp_freq "$CPU_MIN_FREQ"); fi
    [ "$_lo" -gt "$_hi" ] && _lo=$_hi
    # The kernel rejects min > max, so order the writes around the current max.
    _curmax=$(cat "${_p}scaling_max_freq" 2>/dev/null || :)
    # write returns nonzero for a skipped node; that is not an error here.
    if is_num "$_curmax" && [ "$_lo" -gt "$_curmax" ]; then
      write "${_p}scaling_max_freq" "$_hi" || :
      [ "$FT_MIN" -gt 0 ] && { write "${_p}scaling_min_freq" "$_lo" || :; }
    else
      [ "$FT_MIN" -gt 0 ] && { write "${_p}scaling_min_freq" "$_lo" || :; }
      write "${_p}scaling_max_freq" "$_hi" || :
    fi
  done
  return 0
}

# cpu_boost_map <floor%> — "cpu:freq" pairs for cpu_boost, each from its own table.
cpu_boost_map() {
  _S=${SYSFS_ROOT:-}
  _map=""
  for _c in "$_S"/sys/devices/system/cpu/cpu[0-9]*/cpufreq/; do
    freq_table "$_c"
    [ -n "$FT_MAX" ] && [ -n "$FT_MIN" ] || continue
    _n=${_c%/cpufreq/}
    _n=${_n##*/cpu}
    _map="$_map $_n:$(freq_floor "$1")"
  done
  echo "${_map# }"
}

# cluster_freq <first|last> <floor%> — a step from the lowest or highest cluster,
# falling back to CPU_MAXFREQ when no cluster exposes a table.
cluster_freq() {
  _sel=""
  for _p in $(cpu_policies); do
    [ "$1" = first ] && [ -n "$_sel" ] && break
    _sel=$_p
  done
  FT_MIN="" FT_MAX="" FT_LIST=""
  [ -n "$_sel" ] && freq_table "$_sel"
  if [ -z "$FT_MAX" ] || [ -z "$FT_MIN" ]; then
    echo "${CPU_MAXFREQ:-}"
    return 0
  fi
  freq_floor "$2"
}

# gpu_freq <floor%|ceil%> <percent> — a GPU step from its devfreq table (Hz).
gpu_freq() {
  freq_table "$GPU_DIR/devfreq/" ""
  if [ -z "$FT_MAX" ]; then
    is_num "${GPU_MAXFREQ:-}" || return 0
    FT_MAX=$GPU_MAXFREQ
    FT_MIN=0
  fi
  [ -n "$FT_MIN" ] || FT_MIN=0
  case "$1" in
  floor) freq_floor "$2" ;;
  *) freq_ceil "$2" ;;
  esac
}
