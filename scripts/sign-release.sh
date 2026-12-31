#!/bin/sh
# Moves a release APK to the private key in signing/new, so that copies signed with the old key can still update.
# Android 9 and newer check the new key; Android 8 only understands the old one, so both sign.
# Usage: scripts/sign-release.sh path/to.apk          signs the file in place
#        scripts/sign-release.sh --check path/to.apk  only checks that it carries both keys
set -eu

check=
[ "${1:-}" != --check ] || { check=1; shift; }
apk="${1:?usage: sign-release.sh [--check] path/to.apk}"
[ -n "${ANDROID_HOME:-}" ] || { echo "ANDROID_HOME is not set"; exit 1; }
if [ -z "$check" ] && [ ! -d signing/new ]; then
  echo "No signing/new, so $apk keeps your own key. It can't update the published app."
  exit 0
fi
apksigner=$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -n 1)

if [ -z "$check" ]; then
  OLD_PASSWORD=$(sed -n 's/^KEYSTORE_PASSWORD=//p' signing/release.properties)
  export OLD_PASSWORD

  "$apksigner" sign --lineage signing/new/key-rotation.lineage --rotation-min-sdk-version 28 \
    --ks signing/release.keystore --ks-key-alias androidtweaker --ks-pass env:OLD_PASSWORD \
    --next-signer --ks signing/new/release.keystore --ks-key-alias androidtweaker --ks-pass file:signing/new/password.txt \
    "$apk"
  rm -f "$apk.idsig"
fi

signer() { "$apksigner" verify --min-sdk-version "$1" --max-sdk-version "$2" --print-certs "$apk" | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u; }
old=18d652773c0efeac56923f28d0deb8ed6136e6dbe025eae7af981994384146c5
new=17442dd0c7528141ecd4bb51ec57c6bb27f16cb316cc0ff4d8c6fffadc64dc98
if [ "$(signer 26 27)" != $old ] || [ "$(signer 28 37)" != $new ]; then
  echo "error: $apk is not signed with AndroidTweaker's old and new key"
  exit 1
fi
echo "$apk is signed with the new key, and the old one for Android 8."
