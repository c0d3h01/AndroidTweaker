#!/system/bin/sh
# name: Files
# about: Limits on file notices and leases.

write /proc/sys/fs/dir-notify-enable 0
write /proc/sys/fs/lease-break-time 20
write /proc/sys/fs/leases-enable 1
