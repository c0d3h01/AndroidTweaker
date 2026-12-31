#!/system/bin/sh
# name: GPU
# about: Speed limits, power level and idle timer of the graphics chip.

case $MODE in
  battery)     floor=0   ceiling=70  ;;
  balanced)    floor=0   ceiling=100 ;;
  performance) floor=40  ceiling=100 ;;
  gaming)      floor=100 ceiling=100 ;;
esac
ceiling=${GPU_CEILING_PCT:-$ceiling}
gpu_limits "$floor" "$ceiling" && limited=1

# Gaming ignores the vendor's heat limits, but only with the thermal script on.
cool=1
[ "$MODE" = gaming ] && group_on thermal && cool=0

gpu=$(gpu_folder)
if [ -n "$gpu" ]; then
  #                            battery balanced performance gaming
  write "$gpu/throttling"      $cool
  write "$gpu/thermal_pwrlevel" 0
  tune "$gpu/devfreq/adrenoboost" 0     0       2          3
  tune "$gpu/force_no_nap"       0     0       0          1
  tune "$gpu/force_bus_on"       0     0       0          1
  tune "$gpu/force_clk_on"       0     0       0          1
  tune "$gpu/force_rail_on"      0     0       0          1
  tune "$gpu/bus_split"          1     1       0
  tune "$gpu/idle_timer"         36    96      80
  case $MODE in
    battery|balanced) level=$(get "$gpu/min_pwrlevel") ;;
    *) level=$(get "$gpu/max_pwrlevel") ;;
  esac
  write "$gpu/default_pwrlevel" "$level"
elif [ -z "$limited" ]; then
  log "skip: no known GPU controls"
fi

# MediaTek: "Lock GPU in Gaming" on the Heat page.
if [ "$MODE" = gaming ] && [ "$FEATURE_GPU_LOCK" = 1 ]; then
  gpu_lock "${GPU_CEILING_PCT:-100}"
else
  gpu_unlock
fi
write_if /proc/gpufreq/gpufreq_limited_thermal_ignore $((1 - cool))
write_if /proc/mali/dvfs_enable 1
write_if /sys/module/pvrsrvkm/parameters/gpu_dvfs_enable 1
write_if /sys/module/simple_gpu_algorithm/parameters/simple_gpu_activate 1

idler=/sys/module/adreno_idler/parameters
if has $idler; then
  tune $idler/adreno_idler_active           Y     Y     N
  tune $idler/adreno_idler_idleworkload     10000 6000  -
  tune $idler/adreno_idler_downdifferential 35    25    -
  tune $idler/adreno_idler_idlewait         15    25    -
fi
