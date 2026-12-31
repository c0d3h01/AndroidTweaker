#!/system/bin/sh
# name: Network
# about: Connection timeouts and buffer sizes.

n=/proc/sys/net
#                             battery balanced performance
tune $n/ipv4/tcp_fin_timeout     20      30      30
tune $n/ipv4/tcp_keepalive_time  300     600     600
write $n/ipv4/tcp_tw_reuse 1

case $MODE in
  battery)  most=4194304  send=16384 ;;
  balanced) most=6291456  send=87380 ;;
  *)        most=12582912 send=87380 ;;
esac
# Phones with fast modems come with bigger buffers. This never goes below those.
write_max $n/ipv4/tcp_rmem "4096 87380 $most"
write_max $n/ipv4/tcp_wmem "4096 $send $most"
write_max $n/core/rmem_max $most
write_max $n/core/wmem_max $most
