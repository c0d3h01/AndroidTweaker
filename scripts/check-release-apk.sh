#!/bin/sh
# Fails when the committed release APK was not rebuilt for the current source version.
# Usage: scripts/check-release-apk.sh app/release/androidtweaker.apk
set -eu

apk="${1:-app/release/androidtweaker.apk}"
[ -n "${ANDROID_HOME:-}" ] || { echo "ANDROID_HOME unset"; exit 1; }

aapt2=$(ls -d "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -n 1)
want_code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
want_name=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts)
badging=$("$aapt2" dump badging "$apk")
got_code=$(printf '%s\n' "$badging" | sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p")
got_name=$(printf '%s\n' "$badging" | sed -n "s/^package: .*versionName='\([^']*\)'.*/\1/p")

if [ "$want_code" != "$got_code" ] || [ "$want_name" != "$got_name" ]; then
  echo "$apk is $got_name (build $got_code), but app/build.gradle.kts specifies $want_name (build $want_code)."
  echo "Run 'make release' and commit the updated APK."
  exit 1
fi
echo "Release APK matches source version $want_name (build $want_code)."
