#!/system/bin/sh
# name: Storage
# about: How much is read ahead, how requests queue up, and whether storage may slow its clock.

# UFS storage normally slows down between requests.
for ufs in $(list /sys/bus/platform/devices '*ufs*'); do
  gaming "$ufs/clkscale_enable" 0
  gaming "$ufs/clkgate_enable" 0
done

for disk in $(list /sys/block); do
  has "$disk/queue" || continue
  write "$disk/queue/add_random" 0
  write "$disk/queue/iostats" 0
  # In KB. Your own number in the app wins.
  if [ -n "$IO_READ_AHEAD" ]; then
    write "$disk/queue/read_ahead_kb" "$IO_READ_AHEAD"
  else
    tune "$disk/queue/read_ahead_kb" 128 128 512
  fi
  # eMMC storage and SD cards depend on merged requests.
  write "$disk/queue/nomerges" 0
  tune "$disk/queue/rq_affinity" 0 1 2
  # Loop, RAM and mapped devices have no queue of their own.
  has "$disk/device" && tune "$disk/queue/nr_requests" 64 64 256
done
exit 0
