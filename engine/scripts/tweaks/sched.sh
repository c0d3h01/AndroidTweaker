#!/system/bin/sh
# name: Scheduler
# about: How tasks wake up, move between cores and share time. Newer kernels lack most of these.

case $MODE in
  battery)  features="NEXT_BUDDY TTWU_QUEUE NO_WAKEUP_PREEMPTION NO_GENTLE_FAIR_SLEEPERS ARCH_POWER" ;;
  balanced) features="NEXT_BUDDY TTWU_QUEUE NO_GENTLE_FAIR_SLEEPERS WAKEUP_PREEMPTION" ;;
  *)        features="NEXT_BUDDY TTWU_QUEUE NO_GENTLE_FAIR_SLEEPERS NO_WAKEUP_PREEMPTION" ;;
esac
for feature in $features; do
  write_if /sys/kernel/debug/sched_features "$feature"
done

k=/proc/sys/kernel
#                                    battery balanced performance gaming
tune $k/sched_child_runs_first          1       0       0
# 1 moves everything to the big cores, which heats the phone up.
tune $k/sched_boost                     0       0       0       1
tune $k/perf_cpu_time_max_percent       10      15      25
tune $k/sched_latency_ns                8000000 4000000 10000000
tune $k/sched_min_granularity_ns        2000000 500000  1666666
tune $k/sched_wakeup_granularity_ns     4000000 2000000 5000000
tune $k/sched_nr_migrate                8       32      128
tune $k/sched_conservative_pl           -       -       0
write $k/sched_autogroup_enabled 1
write $k/random/urandom_min_reseed_secs 90
write $k/sched_tunable_scaling 0
write $k/sched_migration_cost_ns 5000000
write $k/sched_min_task_util_for_colocation 0
write $k/sched_schedstats 0
write $k/sched_sync_hint_enable 0
write $k/sched_user_hint 0
tune_if /sys/kernel/sched/gentle_fair_sleepers 0 1 0

# The kernel script sets these too, and its values win.
if ! group_on kernel; then
  tune $k/random/read_wakeup_threshold  64      64      128
  tune $k/random/write_wakeup_threshold 128     256     1024
  # A choice on the kernel's command line is locked.
  case $(get /proc/cmdline) in
    *printk.devkmsg=*) ;;
    *) write $k/printk_devkmsg off ;;
  esac
fi
