#!/bin/sh
# Records app/src/main/baseline-prof.txt: the code that Android compiles ahead of the
# first start. Needs one emulator with root (Android 13 or newer, no Play Store image).
# Run it after large changes to the screens: make baseline-profile
set -eu
cd "$(dirname "$0")/.."
app=com.c0d3h01.androidtweaker
adb=${ANDROID_HOME:+$ANDROID_HOME/platform-tools/}adb
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

[ "$("$adb" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo "Connect an emulator, not a phone"; exit 1; }
"$adb" root >/dev/null && sleep 2 && "$adb" wait-for-device
./gradlew :app:assembleRelease -PrecordProfile -q
"$adb" install -r app/build/outputs/apk/release/app-release.apk >/dev/null

tap() {
  "$adb" shell 'uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml; rm /sdcard/ui.xml' >"$work/ui.xml"
  at=$(tr '>' '\n' <"$work/ui.xml" | grep -E "(text|content-desc)=\"$1\"" | tail -n 1 |
    sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
  if [ -z "$at" ]; then
    [ "${2:-}" = optional ] && return 0
    echo "\"$1\" is not on the screen" && exit 1
  fi
  # shellcheck disable=SC2086
  set -- $at
  "$adb" shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
  sleep 1
}
scroll() {
  size=$("$adb" shell wm size | tail -n 1 | sed 's/.*: //' | tr -d '\r')
  x=$((${size%x*} / 2)) y=${size#*x}
  "$adb" shell "for i in 1 2; do input swipe $x $((y * 3 / 4)) $x $((y / 4)) 200; done; for i in 1 2 3; do input swipe $x $((y / 4)) $x $((y * 3 / 4)) 200; done"
  sleep 1 # The bar at the bottom unfolds at the top of a page.
}

"$adb" shell am force-stop $app
"$adb" shell cmd package compile --reset $app >/dev/null
"$adb" shell am start -W -n $app/.MainActivity >/dev/null
sleep 3
tap Close optional # the guide of the first start
for screen in Home Battery Tweaks Settings; do
  tap "$screen"
  scroll
done
for _ in 1 2 3; do
  "$adb" shell "am force-stop $app; am start -W -n $app/.MainActivity" >/dev/null
  sleep 2
done
# Asks the running app to write down what it used so far.
"$adb" shell "kill -s USR1 \$(pidof $app)"
sleep 2
"$adb" shell cmd package dump-profiles --dump-classes-and-methods $app >/dev/null
"$adb" shell "cat /data/misc/profman/$app*.txt" | tr -d '\r' >"$work/profile"
# Generated lambdas and proxies get other names in the next build. AndroidX libraries
# bring their own rules; recorded again they add 6 MB here and no speed.
grep -E '^[HSP]*L' "$work/profile" | grep -vE 'ExternalSyntheticLambda|\$\$Lambda|\$Proxy' | grep -vE '^[HSP]*Landroidx/' |
  LC_ALL=C sort -u >"$work/rules"
[ "$(wc -l <"$work/rules")" -gt 1000 ] || { echo "The profile is nearly empty"; exit 1; }
cp "$work/rules" app/src/main/baseline-prof.txt
wc -l app/src/main/baseline-prof.txt
