#!/bin/sh
# Fails unless an APK carries AndroidTweaker's new key and the link that lets it update copies signed with the old one.
# Usage: scripts/check-signature.sh path/to.apk
set -eu

apk="${1:?usage: check-signature.sh path/to.apk}"
[ -n "${ANDROID_HOME:-}" ] || { echo "ANDROID_HOME is not set"; exit 1; }
apksigner=$(ls -d "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -n 1)
signer() { "$apksigner" verify --min-sdk-version "$1" --max-sdk-version "$2" --print-certs "$apk" 2>/dev/null | sed -n 's/.*certificate SHA-256 digest: //p' | sort -u; }

old=18d652773c0efeac56923f28d0deb8ed6136e6dbe025eae7af981994384146c5
new=17442dd0c7528141ecd4bb51ec57c6bb27f16cb316cc0ff4d8c6fffadc64dc98
if [ "$(signer 26 27)" != $old ] || [ "$(signer 28 37)" != $new ] ||
  ! "$apksigner" lineage --in "$apk" --print-certs 2>/dev/null | grep -q $old; then
  echo "error: $apk is not signed with AndroidTweaker's new key and linked to the old one"
  exit 1
fi
echo "$apk: new key, linked to the old one."
