#!/system/bin/sh
# name: Clear caches
# about: Clears the caches of all apps, and old crash reports.

# `cmd package` can't do this on Android 8.
run pm trim-caches 999G
for folder in /data/anr /data/tombstones /data/dropbox /data/system/dropbox; do
  empty_folder $folder
done
log "clean: caches and crash logs trimmed"
