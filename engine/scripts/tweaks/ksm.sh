#!/system/bin/sh
# name: Memory merging
# about: Merges equal memory pages. Saves RAM and costs CPU time.

for node in /sys/kernel/mm/ksm/run /sys/kernel/mm/uksm/run; do
  if has $node; then
    tune $node 0 1 1 0
    break
  fi
done
