#!/system/bin/sh
# name: Battery Saver
# about: Turns Android's Battery Saver on in Battery, and off in the other modes.

case $MODE in
  battery) setting put global low_power 1 ;;
  *)       setting put global low_power 0 ;;
esac
