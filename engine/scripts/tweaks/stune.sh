#!/system/bin/sh
# name: CPU boost
# about: Extra speed for the app on the screen.

# Newer kernels: the least load, in percent, that the kernel assumes for the visible app.
uclamp=/dev/cpuctl/top-app/cpu.uclamp.min
if has $uclamp; then
  phone=$(own $uclamp)
  value=$phone
  case $MODE in performance) boost=20 ;; gaming) boost=50 ;; *) boost=0 ;; esac
  # The phone's own boost stays if it is stronger.
  case ${phone%%.*} in
    ''|*[!0-9]*) ;;
    *) [ "${phone%%.*}" -lt $boost ] && value=$boost.00 ;;
  esac
  write $uclamp "$value"
fi

# Older kernels
s=/dev/stune
if has $s; then
  #                                     battery balanced performance
  tune $s/foreground/schedtune.boost       0       0       50
  tune $s/foreground/schedtune.prefer_idle 1       1       0
  tune $s/top-app/schedtune.boost          5       10      50
  write $s/top-app/schedtune.prefer_idle 1
  for group in $s/background $s/rt $s; do
    write "$group/schedtune.boost" 0
    write "$group/schedtune.prefer_idle" 0
  done
fi
