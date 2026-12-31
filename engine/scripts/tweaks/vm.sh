#!/system/bin/sh
# name: Memory
# about: How readily the phone swaps, and when it writes changes to storage.

v=/proc/sys/vm
#                               battery balanced performance
tune $v/dirty_background_ratio     5       10      5
tune $v/dirty_ratio                50      30      20
tune $v/dirty_expire_centisecs     3000    1000    500
tune $v/vfs_cache_pressure         50      50      100
write $v/dirty_writeback_centisecs 3000
write $v/page-cluster 0
write $v/stat_interval 60
# Your own number in the app wins.
write $v/swappiness "${VM_SWAPPINESS:-100}"
write $v/laptop_mode 0

# Tidying memory in advance takes CPU time in the middle of a game.
gaming $v/compaction_proactiveness 0
gaming $v/watermark_boost_factor 0

# Kernels before 4.12 can end apps by themselves. The last two numbers are for
# apps in the background: they make room for the game earlier.
killer=/sys/module/lowmemorykiller/parameters/minfree
if has $killer; then
  IFS=,
  # shellcheck disable=SC2046
  set -- $(own $killer)
  unset IFS
  [ $# -eq 6 ] && gaming $killer "$1,$2,$3,$4,$(($5 + $5 / 2)),$(($6 + $6 / 2))"
fi
exit 0
