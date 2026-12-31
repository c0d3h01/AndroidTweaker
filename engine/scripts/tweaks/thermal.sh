#!/system/bin/sh
# name: Thermal
# about: Loosens the old Qualcomm heat limits in Performance and Gaming. This can make the phone hotter.

t=/sys/module/msm_thermal
if has $t; then
  tune $t/vdd_restriction/enabled 1 0 0
  tune $t/core_control/enabled    1 1 0
  tune $t/parameters/enabled      Y Y N
fi
tune_if /sys/module/workqueue/parameters/power_efficient    Y Y N
tune_if /sys/devices/system/cpu/sched_mc_power_savings      2 1 0
# Gaming also stops the vendor's heat services. The app does that itself after
# this script, so that they always come back.
