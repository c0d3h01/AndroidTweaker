#!/system/bin/sh
# name: CPU
# about: Governor, boost and speed limits. Percentages are shares of each cluster's own range.

case $MODE in
  battery)     floor=0   ceiling=70  hispeed=50  ;;  # stops where more speed costs far more energy
  balanced)    floor=0   ceiling=100 hispeed=100 ;;
  performance) floor=30  ceiling=100 hispeed=100 ;;  # starts warm but can still idle
  gaming)      floor=100 ceiling=100 hispeed=100 ;;  # held at the top, whatever the heat
esac

# How fast a governor follows the load. Delays in microseconds, speeds in kHz.
#    file                      battery balanced performance
tune_governor() {
  case $1 in
    schedutil)
      tune "$2/up_rate_limit_us"        8000  4000  500
      tune "$2/down_rate_limit_us"      32000 16000 20000
      tune "$2/pl"                      0     0     1
      group_on kernel || tune "$2/iowait_boost_enable" 0 0 1
      # Kernels with only this one use it in both directions.
      tune "$2/rate_limit_us"           8000  4000  500
      tune "$2/hispeed_load"            99    89    80
      write "$2/hispeed_freq" "$3"
      ;;
    interactive)
      tune "$2/timer_rate"              50000 40000 20000
      write "$2/use_migration_notif"     1
      write "$2/ignore_hispeed_on_notif" 1
      write "$2/use_sched_load"          1
      write "$2/fastlane"                1
      tune "$2/fast_ramp_down"          1     0     0
      tune "$2/sampling_rate_min"       75000 50000 20000
      tune "$2/min_sample_time"         75000 50000 20000
      tune "$2/go_hispeed_load"         99    89    80
      write "$2/hispeed_freq" "$3"
      # The kernel script sets these too, and its values win.
      if ! group_on kernel; then
        tune "$2/boost"                 0     0     1
        tune "$2/timer_slack"           50000 40000 20000
        tune "$2/sampling_rate"         50000 40000 20000
      fi
      ;;
    *)
      # The rest of a vendor's governor is tuned for its phone.
      tune_if "$2/up_rate_limit_us"     8000  4000  500
      tune_if "$2/down_rate_limit_us"   32000 16000 20000
      ;;
  esac
}

shared=
for cluster in $(clusters); do
  # Your pick in the app, or the phone's own governor.
  governor=$(governor_for "$cluster") || continue
  write "$cluster/scaling_governor" "$governor"
  if has "$cluster/$governor"; then
    tune_governor "$governor" "$cluster/$governor" "$(cpu_step "$cluster" "$hispeed")"
  else
    shared=$governor
    fastest=$cluster
  fi
done
# Some kernels keep one folder for all clusters. The fastest one's speeds count.
cpu=/sys/devices/system/cpu
if [ -n "$shared" ] && has "$cpu/cpufreq/$shared"; then
  tune_governor "$shared" "$cpu/cpufreq/$shared" "$(cpu_step "$fastest" "$hispeed")"
fi

# How far a touch raises the clocks.
boost=/sys/module/cpu_boost/parameters
if has $boost; then
  case $MODE in performance|gaming) write $boost/input_boost_freq "$(boost_map 60)" ;; esac
  tune $boost/input_boost_ms 0 - 128
fi
boost=/sys/module/cpu_input_boost/parameters
if has $boost; then
  tune $boost/input_boost_duration 0 - 128
  case $MODE in performance|gaming)
    slow=
    for cluster in $(clusters); do
      [ -n "$slow" ] || slow=$cluster
      fast=$cluster
    done
    write $boost/input_boost_freq_hp "$(cpu_step "$fast" 60 floor)"
    write $boost/input_boost_freq_lp "$(cpu_step "$slow" 60 floor)"
    ;;
  esac
fi

cpu_limits "$floor" "${CPU_CEILING_PCT:-$ceiling}"

# Gaming holds the memory and cache buses at full speed. `gaming` puts the
# phone's own value back in every other mode.
for bus in $(list /sys/class/devfreq '*cpubw*' '*gpubw*' '*llcc*' '*ddr*' '*l3*' '*devfreq_mif*'); do
  case $bus in *npu*|*cdsp*|*snoc*) continue ;; esac
  gaming "$bus/min_freq" "$(get "$bus/max_freq")"
done
for bus in DDR LLCC L3; do
  gaming $cpu/bus_dcvs/$bus/boost_freq "$(get $cpu/bus_dcvs/$bus/hw_max_freq)"
done

# Whether the kernel may park cores.
parking=
for core in $(list $cpu 'cpu*'); do
  has "$core/core_ctl/enable" || continue
  parking=1
  tune "$core/core_ctl/enable" 1 1 - -
  case $MODE in performance|gaming) gaming "$core/core_ctl/enable" 0 ;; esac
done
if [ -z "$parking" ]; then
  for core in $(list $cpu 'cpu*'); do
    has "$core/core_ctl/disable" || continue
    tune "$core/core_ctl/disable" 0 0 - -
    case $MODE in performance|gaming) gaming "$core/core_ctl/disable" 1 ;; esac
  done
fi
tune_if $cpu/cpuidle/use_deepest_state 1 1 0
