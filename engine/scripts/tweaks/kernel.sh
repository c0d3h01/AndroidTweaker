#!/system/bin/sh
# name: Kernel
# about: Governor flags, how much CPU background apps get, and fewer wakeups.

cpufreq=/sys/devices/system/cpu/cpufreq
# Governors keep their settings per cluster or in one common folder.
for parent in $(clusters) $cpufreq; do
  for folder in $(list "$parent"); do
    #                                    battery balanced performance
    tune_if "$folder/boost"                 0       1       1
    tune_if "$folder/io_is_busy"            0       1       1
    tune_if "$folder/iowait_boost_enable"   0       1       1
    tune_if "$folder/sampling_rate"         50000   20000   10000
    tune_if "$folder/timer_slack"           20000   10000   5000
  done
done

k=/proc/sys/kernel
tune $k/sched_cfs_boost                 0       0       1
tune $k/random/read_wakeup_threshold    64      128     256
tune $k/random/write_wakeup_threshold   256     512     1024
# A choice on the kernel's command line is locked.
case $(get /proc/cmdline) in
  *printk.devkmsg=*) ;;
  *) write $k/printk_devkmsg off ;;
esac

# Background apps get this share, in percent, of what visible apps get.
case $MODE in battery) percent=25 ;; balanced) percent=42 ;; *) percent=6 ;; esac
visible=1024
for group in foreground top-app; do
  node=/dev/cpuctl/$group/cpu.shares
  has $node || continue
  visible=$(own $node)
  write $node "$visible"
done
for group in $(list /dev/cpuctl '*background*' 'bg_*'); do
  has "$group/cpu.shares" || continue
  phone=$(own "$group/cpu.shares")
  share=$((visible * percent / 100))
  [ "$share" -gt "$phone" ] && share=$phone
  write "$group/cpu.shares" "$share"
done

if [ "$MODE" = battery ]; then
  # Network hardware may no longer keep the phone awake.
  for switch in $(list /sys/module/wakeup/parameters 'enable_wlan*_ws' enable_qcom_rx_wakelock_ws); do
    write "$switch" N
  done
fi
exit 0
