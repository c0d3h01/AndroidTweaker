#!/system/bin/sh
# name: Free memory
# about: Closes background apps and empties the file cache. Apps open more slowly right after it.

run cmd activity kill-all
write /proc/sys/vm/drop_caches 3
write /proc/sys/vm/compact_memory 1
log "clean: RAM reclaimed"
