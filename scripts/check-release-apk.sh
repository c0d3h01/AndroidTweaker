#!/bin/sh
# Fails when the committed release APK was not rebuilt for the current source version.
# Usage: scripts/check-release-apk.sh app/release/androidtweaker.apk
set -eu

apk="${1:-app/release/androidtweaker.apk}"
[ -n "${ANDROID_HOME:-}" ] || { echo "ANDROID_HOME unset"; exit 1; }

aapt2=$(ls -d "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -n 1)
want=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
got=$("$aapt2" dump badging "$apk" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p")

if [ "$want" != "$got" ]; then
  echo "$apk is versionCode $got but app/build.gradle.kts is $want."
  echo "Run 'make release' and commit the updated APK."
  exit 1
fi
echo "Release APK matches source versionCode $want."
