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

# STOCK_SNAPSHOT: file that keeps the first value seen for every node this
# engine changes, so `stock restore` can put the device back exactly.
remember_stock() {
  [ -n "${STOCK_SNAPSHOT:-}" ] || return 0
  [ "${STOCK_RESTORING:-0}" = "1" ] && return 0
  case "$2" in *"
"*) return 0 ;; esac
  _key=$(printf '%s\t' "$1")
  grep -qF "$_key" "$STOCK_SNAPSHOT" 2>/dev/null && return 0
  printf '%s\t%s\n' "$1" "$2" >>"$STOCK_SNAPSHOT" 2>/dev/null
}

write() {
  # An empty value means "no target" (an unknown table or a cleared override).
  [ -n "$2" ] || return 1
  if [ ! -f "$1" ]; then
    TW_MISSING=$((TW_MISSING + 1))
    log "skip: $1 missing" >/dev/null
    return 1
  fi
  _curval=$(cat "$1" 2>/dev/null)
  if [ "$_curval" = "$2" ]; then
    TW_UNCHANGED=$((TW_UNCHANGED + 1))
    log "skip: $1 already $2" >/dev/null
    return 1
  fi
  if [ "${DRY_RUN:-0}" = "1" ]; then
    log "dry-run: $1 $_curval -> $2"
    return 0
  fi
  remember_stock "$1" "$_curval"
  chmod +w "$1" 2>/dev/null
  if ! echo "$2" >"$1" 2>/dev/null; then
    TW_FAILED=$((TW_FAILED + 1))
    log "fail: $1 -> $2"
    return 1
  fi
  TW_WRITTEN=$((TW_WRITTEN + 1))
  log "write: $1 $_curval -> $2"
  return 0
}

# One machine-readable line the app turns into "N changed, M already set…".
print_summary() {
  echo "summary: written=$TW_WRITTEN unchanged=$TW_UNCHANGED missing=$TW_MISSING failed=$TW_FAILED"
}

# restore_stock — write every remembered original value back, then forget them.
restore_stock() {
  _snap="${STOCK_SNAPSHOT:-$MODDIR/custom/stock.snapshot}"
  if [ ! -s "$_snap" ]; then
    log "stock: nothing recorded to restore"
    print_summary
    return 0
  fi
  STOCK_RESTORING=1
  _tab=$(printf '\t')
  # Ceilings first: the kernel rejects a stock minimum above a lowered maximum.
  for _pass in max rest; do
    while IFS="$_tab" read -r _path _val; do
      [ -n "$_path" ] || continue
      case "$_pass:$_path" in max:*max_freq | rest:*) ;; *) continue ;; esac
      case "$_pass:$_path" in rest:*max_freq) continue ;; esac
      # Selector nodes read back as "a [b] c"; the active choice is in brackets.
      case "$_val" in *"["*"]"*)
        _val=${_val#*[}
        _val=${_val%%]*}
        ;;
      esac
      write "$_path" "$_val" || :
    done <"$_snap"
  done
  STOCK_RESTORING=0
  rm -f "$_snap"
  log "stock: restored recorded values"
  print_summary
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
