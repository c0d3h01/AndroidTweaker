#!/system/bin/sh
# name: Clear logs
# about: Empties Android's log buffers.

run logcat -b all -c
log "clean: log buffers cleared"
