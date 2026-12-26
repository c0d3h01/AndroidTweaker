#!/system/bin/sh
# core/common.sh — shared helpers for the on-device tweak engine.
# Sourced by the dispatcher, profiles and tuning and action modules.
# The app exports MODDIR to its extracted asset directory;
# resolve_moddir() fills it when a script is run directly.

# DRY_RUN=1: write() echoes the change instead of touching sysfs.

resolve_moddir() {
  if [ -n "$MODDIR" ] && [ -d "$MODDIR" ]; then
    return 0
  fi
  _rmd="${0%/*}"
  if [ "$_rmd" = "$0" ]; then
    _rmd="."
  fi
  _rmi=0
  while [ "$_rmi" -lt 4 ]; do
    if [ -f "$_rmd/core/common.sh" ]; then
      MODDIR=$(cd "$_rmd" 2>/dev/null && pwd -P)
      return 0
    fi
    _rmd="$_rmd/.."
    _rmi=$((_rmi + 1))
  done
  return 1
}

log() {
  _logfile="${MODDIR:-/tmp}/tweaks.log"
  [ -f "$_logfile" ] || : >"$_logfile" 2>/dev/null
  chmod 666 "$_logfile" 2>/dev/null
  echo "$*" >>"$_logfile" 2>/dev/null
  echo "$*"
}

has() {
  [ -e "$1" ]
}

TW_WRITTEN=0
TW_UNCHANGED=0
TW_MISSING=0
TW_FAILED=0

# Record the first observed value during this boot. Keep the legacy snapshot
# separate so installations with older records never reuse them for new writes.
prepare_stock_snapshot() (
  _boot=$(cat /proc/sys/kernel/random/boot_id 2>/dev/null) || return 1
  case "$_boot" in '' | *[!0-9a-f-]*) return 1 ;; esac
  IFS= read -r _saved < "$1" 2>/dev/null || _saved=
  [ "$_saved" != "boot=$_boot" ] || return 0
  umask 077
  _next=$(mktemp "$1.XXXXXX") || return 1
  trap 'rm -f "$_next"' EXIT
  printf 'boot=%s\n' "$_boot" > "$_next" && mv -f "$_next" "$1"
)

remember_stock() (
  [ -n "${STOCK_SNAPSHOT:-}" ] || return 1
  _tab=$(printf '\t')
  case "$2" in '' | *"$_tab"* | *"
"*) return 1 ;; esac
  if [ -f "$STOCK_SNAPSHOT" ]; then
    while IFS="$_tab" read -r _path _value; do
      [ "$_path" != "$1" ] || return 0
    done < "$STOCK_SNAPSHOT"
  fi
  umask 077
  printf '%s\t%s\n' "$1" "$2" >> "$STOCK_SNAPSHOT"
)

write() {
  # An empty value means "no target" (an unknown table or a cleared override).
  [ -n "$2" ] || return 1
  if [ ! -f "$1" ]; then
    TW_MISSING=$((TW_MISSING + 1))
    log "skip: $1 missing"
    return 1
  fi
  # These kernel endpoints trigger one-shot operations and store no setting.
  case "$1" in
    "${SYSFS_ROOT:-}"/proc/sys/vm/drop_caches | "${SYSFS_ROOT:-}"/proc/sys/vm/compact_memory)
      _curval=
      ;;
    *)
      if ! _curval=$(cat "$1" 2>/dev/null) || [ -z "$_curval" ]; then
        TW_FAILED=$((TW_FAILED + 1))
        log "skip: $1 previous value unreadable"
        return 1
      fi
      ;;
  esac
  if [ "$_curval" = "$2" ]; then
    TW_UNCHANGED=$((TW_UNCHANGED + 1))
    log "skip: $1 already $2" >/dev/null
    return 1
  fi
  if [ "${DRY_RUN:-0}" = "1" ]; then
    log "dry-run: $1 $_curval -> $2"
    return 0
  fi
  if [ -n "$_curval" ] && ! remember_stock "$1" "$_curval" 2>/dev/null; then
    TW_FAILED=$((TW_FAILED + 1))
    log "skip: $1 previous value could not be saved"
    return 1
  fi
  if ! printf '%s\n' "$2" 2>/dev/null >"$1"; then
    TW_FAILED=$((TW_FAILED + 1))
    log "fail: $1 -> $2"
    return 1
  fi
  case "$1" in
    */cpufreq/*/scaling_min_freq | */cpufreq/*/scaling_max_freq | */cpufreq/scaling_min_freq | */cpufreq/scaling_max_freq)
      if ! _actual=$(cat "$1" 2>/dev/null) || [ "$_actual" != "$2" ]; then
        TW_FAILED=$((TW_FAILED + 1))
        log "fail: $1 requested $2, read back ${_actual:-unavailable}"
        return 1
      fi
      ;;
  esac
  TW_WRITTEN=$((TW_WRITTEN + 1))
  log "write: $1 $_curval -> $2"
  return 0
}

# prioritize <nice> <name> — give the processes that pgrep finds this nice value.
# Android's renice adds to the current value, so pass the difference: repeated
# applies must not add up. A process that already has a stronger value keeps it.
prioritize() {
  for _pid in $(pgrep "$2"); do
    # The name in parentheses can contain spaces. Nice is the 17th field after it.
    IFS= read -r _stat 2>/dev/null <"${SYSFS_ROOT:-}/proc/$_pid/stat" || continue
    _stat=${_stat##*") "}
    _nice=$(set -- $_stat && echo "${17:-}")
    [ -n "$_nice" ] || continue
    if [ "$1" -lt 0 ]; then
      [ "$_nice" -gt "$1" ] || continue
    else
      [ "$_nice" -lt "$1" ] || continue
    fi
    renice -n $(($1 - _nice)) "$_pid" >/dev/null 2>&1
  done
}

# One machine-readable line the app turns into "N changed, M already set…".
print_summary() {
  echo "summary: written=$TW_WRITTEN unchanged=$TW_UNCHANGED missing=$TW_MISSING failed=$TW_FAILED"
}

is_root() {
  [ "$(id -u 2>/dev/null)" = "0" ]
}

# Groups that only work as uid 0. Shizuku runs the engine as shell, so these
# are skipped instead of logging a wall of failed sysfs writes.
ROOT_ONLY_GROUPS="cpu gpu io sched stune thermal vm fs ksm renice kernel network"

# want <group> — false when the profile's custom conf disabled that group, or
# when the group needs root and the engine runs through Shizuku.
# Unset TWEAK_GROUPS means no conf was written, so every group applies.
want() {
  if ! is_root; then
    case " $ROOT_ONLY_GROUPS " in
    *" $1 "*)
      log "group needs root: $1"
      return 1
      ;;
    esac
  fi
  if [ -z "${TWEAK_GROUPS+set}" ]; then
    return 0
  fi
  case " $TWEAK_GROUPS " in
  *" $1 "*) return 0 ;;
  esac
  log "group off: $1"
  return 1
}

# Source the app-written overrides (group selection + value limits) for the
# profile the dispatcher is applying. Absent file keeps built-in defaults.
load_custom() {
  if [ -z "${CUSTOM_PROFILE:-}" ]; then
    return 0
  fi
  _custom_conf="$MODDIR/custom/$CUSTOM_PROFILE.conf"
  if [ -f "$_custom_conf" ]; then
    . "$_custom_conf"
    log "custom: $_custom_conf groups=[${TWEAK_GROUPS:-unset}]"
  fi
  return 0
}

# Source the app-written feature switches (charging, doze, cleanup, apps).
# This file is global: it is not tied to the profile being applied.
load_features() {
  _feature_conf="$MODDIR/custom/features.conf"
  if [ -f "$_feature_conf" ]; then
    . "$_feature_conf"
    log "features: $_feature_conf"
  fi
  return 0
}
