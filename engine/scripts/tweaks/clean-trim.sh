#!/system/bin/sh
# name: Trim storage
# about: Tells the storage which blocks are free. Android also does this by itself while charging.

later fstrim /cache
if run fstrim /data; then
  log "clean: storage trimmed"
else
  log "clean: storage could not be trimmed"
  exit 1
fi
