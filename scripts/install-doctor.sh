#!/bin/sh
# Explains why a built APK won't install over the copy on an ADB-connected phone.
# Usage: scripts/install-doctor.sh [path/to.apk]   (default: app/release/androidtweaker.apk)
set -eu

apk="${1:-app/release/androidtweaker.apk}"
pkg=com.c0d3h01.androidtweaker
[ -n "${ANDROID_HOME:-}" ] || { echo "ANDROID_HOME is not set"; exit 1; }
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)
[ -f "$apk" ] || { echo "No APK at $apk. Run: make release"; exit 1; }

signer() { "$tools/apksigner" verify --print-certs "$1" 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: //p' | head -n 1; }
code() { "$tools/aapt2" dump badging "$1" 2>/dev/null | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p"; }

echo "Built APK: $apk"
if ! "$tools/apksigner" verify "$apk" >/dev/null 2>&1; then
  echo "  ✗ The APK is not signed. Check KEYSTORE_* in signing/release.properties or local.properties."
  exit 1
fi
built_signer=$(signer "$apk")
built_code=$(code "$apk")
echo "  versionCode $built_code, signer $built_signer"

repo_signer=18d652773c0efeac56923f28d0deb8ed6136e6dbe025eae7af981994384146c5
if [ "$built_signer" != "$repo_signer" ]; then
  echo "  ! Not signed with the project key that official releases use."
  if [ -f local.properties ] && grep -q '^KEYSTORE_FILE' local.properties; then
    echo "    local.properties overrides KEYSTORE_FILE; remove the KEYSTORE_* lines to build with the project key."
  fi
fi

command -v adb >/dev/null 2>&1 || { echo "adb not found; connect a phone to compare with the installed copy."; exit 0; }
if [ "$(adb get-state 2>/dev/null || true)" != device ]; then
  echo "No phone connected over ADB; enable USB debugging to compare with the installed copy."
  exit 0
fi

path=$(adb shell pm path "$pkg" 2>/dev/null | sed -n 's/^package://p' | head -n 1 | tr -d '\r')
if [ -z "$path" ]; then
  echo "Phone: $pkg is not installed (check other users/work profile: adb shell pm list packages -u --user all | grep tweaker)."
  echo "Installing for a detailed error if it still fails:"
  adb install "$apk"
  exit $?
fi

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
adb pull "$path" "$tmp/installed.apk" >/dev/null
installed_signer=$(signer "$tmp/installed.apk")
installed_code=$(code "$tmp/installed.apk")
echo "Installed: versionCode $installed_code, signer $installed_signer"

status=0
if [ "$installed_signer" != "$built_signer" ]; then
  echo "  ✗ Different signing key. Android cannot update across keys (INSTALL_FAILED_UPDATE_INCOMPATIBLE)."
  echo "    Fix: build with the same key as the installed copy, or uninstall it first (this deletes its data):"
  echo "         adb uninstall $pkg && adb install $apk"
  status=1
fi
if [ "${installed_code:-0}" -gt "${built_code:-0}" ]; then
  echo "  ✗ Downgrade: installed $installed_code > built $built_code (INSTALL_FAILED_VERSION_DOWNGRADE)."
  echo "    Fix: bump versionCode above $installed_code, or uninstall first."
  status=1
fi
if [ $status -eq 0 ]; then
  echo "  ✓ Same key and not a downgrade. Installing to get Android's exact answer:"
  adb install -r "$apk"
fi
exit $status
