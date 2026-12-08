#!/system/bin/sh
# dispatcher.sh — CLI parse + route for the app's on-device engine.
# The app exports MODDIR to its extracted assets and runs:
#   MODDIR=<dir> sh <dir>/dispatcher.sh apply <profile>
#   MODDIR=<dir> sh <dir>/dispatcher.sh feature
#   MODDIR=<dir> sh <dir>/dispatcher.sh charge|doze|throttle|clean|apps|...
# There is no daemon or property watcher; the app applies profiles directly.
# Under Shizuku the same script runs as uid 2000: `settings`, `cmd`, `pm` and
# `dumpsys` keep working, sysfs groups are skipped by want().

if [ -z "${MODDIR:-}" ] || [ ! -f "$MODDIR/core/common.sh" ]; then
  MODDIR=$(cd "${0%/*}" 2>/dev/null && pwd -P)
fi
export MODDIR

. "$MODDIR/core/common.sh"
. "$MODDIR/core/freq.sh"
. "$MODDIR/core/notify.sh"
. "$MODDIR/core/detect.sh"
. "$MODDIR/actions/display.sh"
. "$MODDIR/actions/thermal.sh"
. "$MODDIR/actions/network.sh"
. "$MODDIR/actions/doze.sh"
. "$MODDIR/actions/charging.sh"
. "$MODDIR/actions/cleanup.sh"
. "$MODDIR/actions/apps.sh"
. "$MODDIR/actions/maintenance.sh"

# Reject legacy live restoration before dispatching any actions.
if [ "${1:-}" = stock ]; then
  echo "Live stock restore is disabled. Turn off Reapply on boot and restart." >&2
  exit 2
fi

STOCK_SNAPSHOT="$MODDIR/custom/kernel.snapshot"
if ! prepare_stock_snapshot "$STOCK_SNAPSHOT" 2>/dev/null; then
  STOCK_SNAPSHOT=
fi

usage() {
  cat >&2 <<'EOF'
usage: dispatcher.sh <command>
  apply <battery|balanced|performance>
  feature                     apply the global feature switches
  charge [reset]              enforce or release the monitor's charging hold
  doze [force|now|restore]    idle timings, forced idle, or restore
  doze unlist <pkg>...        remove packages from the doze whitelist
  throttle <on|off>           thermal throttling
  clean <ram|cache|logs|art>  one-shot maintenance
  apps | apps-reset           per-app game-mode profiles
  apps-standard <pkg>...      return packages to the standard game mode
  phantom-reset               restore the stock phantom process limit
  bloat                       remove the selected bloatware for user 0
  bg-kill | power-save on|off | datasaver on|off
  restore <pkg>               reinstall an app removed for the user
  resolution <default|low|high|16:9>
  fps <n|0>                   refresh-rate cap
  misc
EOF
  exit 1
}

# Global switches applied after every profile.
apply_features() {
  apply_doze_features
  apply_cleanup
  apply_network_settings
  apply_apps
  if [ "${FEATURE_THROTTLE_OFF:-0}" = "1" ]; then
    is_root && throttle off
  else
    is_root && throttle on
  fi
  [ "${RESOLUTION:-default}" != "default" ] && set_resolution "$RESOLUTION"
  [ -n "${PEAK_FPS:-}" ] && [ "$PEAK_FPS" != "0" ] && set_peak_fps "$PEAK_FPS"
  return 0
}

do_apply() {
  case "$1" in
  battery | balanced | performance) ;;
  *)
    usage
    ;;
  esac
  notify "applying : $1"
  detect_devices
  CUSTOM_PROFILE="$1"
  . "$MODDIR/profiles/$1.sh"
  apply_profile
  if want system; then
    case "$1" in
    battery) settings put global low_power 1 ;;
    *) settings put global low_power 0 ;;
    esac
  fi
  apply_features
  print_summary
  notify "Applied : $1"
}

case "${1:-}" in
apply)
  [ -n "${2:-}" ] || usage
  load_features
  do_apply "$2"
  ;;
feature)
  load_features
  apply_features
  print_summary
  notify "Features applied"
  ;;
charge)
  load_features
  case "${2:-apply}" in
  apply) apply_charge ;;
  reset) reset_charge ;;
  *) usage ;;
  esac
  ;;
doze)
  load_features
  case "${2:-apply}" in
  force) doze_force ;;
  now) doze_now ;;
  unforce) doze_unforce ;;
  unlist)
    shift 2
    doze_unlist "$@"
    ;;
  restore) doze_restore ;;
  *) apply_doze_features ;;
  esac
  ;;
throttle)
  load_features
  case "${2:-}" in
  on | off) throttle "$2" ;;
  *) usage ;;
  esac
  ;;
clean)
  load_features
  case "${2:-}" in
  ram) clean_ram ;;
  cache) clean_cache ;;
  logs) clean_logs ;;
  art) echo "Use the ART compilation panel to select a mode and packages." >&2; exit 2 ;;
  *) usage ;;
  esac
  ;;
apps)
  load_features
  apply_apps
  ;;
apps-reset)
  load_features
  apps_reset
  ;;
apps-standard)
  shift
  apps_standard "$@"
  ;;
phantom-reset)
  phantom_reset
  ;;
bloat)
  load_features
  remove_bloat
  ;;
bg-kill)
  am kill-all >/dev/null 2>&1
  ;;
power-save)
  settings put global low_power "$([ "${2:-}" = "on" ] && echo 1 || echo 0)" >/dev/null 2>&1
  ;;
datasaver)
  cmd netpolicy set restrict-background "$([ "${2:-}" = "on" ] && echo true || echo false)" >/dev/null 2>&1
  ;;
restore)
  load_features
  restore_app "${2:-}"
  ;;
resolution)
  set_resolution "${2:-default}"
  ;;
fps)
  set_peak_fps "${2:-0}"
  ;;
misc)
  load_features
  apply_misc
  notify "Misc Tweaks successfully executed"
  ;;
*)
  usage
  ;;
esac
