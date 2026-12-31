#!/system/bin/sh
# name: Touch and screen
# about: Touch boost and power hints for the panel.

for node in /sys/module/msm_performance/parameters/touchboost /sys/power/pnpmgr/touch_boost; do
  if has $node; then
    tune $node 0 0 1
    break
  fi
done
tune_if /sys/module/battery_saver/parameters/enabled  Y - N
tune_if /sys/kernel/sched/arch_power                  - - 0
tune_if /sys/module/pm2/parameters/idle_sleep_mode    - Y N
tune_if /sys/class/lcd/panel/power_reduce             1 0 0
