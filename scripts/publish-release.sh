#!/bin/sh
# Publishes the committed release APK on GitHub, where installed copies look for updates.
# It changes nothing until you type the version. Usage: make publish
set -eu

apk=app/release/androidtweaker.apk
repo=c0d3h01/AndroidTweaker
stop() { echo "Not published: $*" >&2; exit 1; }

[ "$(git branch --show-current)" = main ] || stop "switch to main first."
[ -z "$(git status --porcelain --untracked-files=no)" ] || stop "commit or put aside your changes first."
git fetch --quiet origin main
commit=$(git rev-parse HEAD)
[ "$commit" = "$(git rev-parse FETCH_HEAD)" ] || stop "main differs from GitHub. Push or pull first."

history=$(gh api --paginate "repos/$repo/releases?per_page=100" \
  --jq '.[] | {tag_name, draft, prerelease, assets: [.assets[] | {name}]} | @json') || stop "can't read the releases on GitHub."
release=$(printf '%s\n' "$history" | env -u GITHUB_OUTPUT python3 scripts/release-channel.py --published) || stop "see above."
field() { printf '%s\n' "$release" | sed -n "s/^$1=//p"; }
version=$(field version)
tag=$(field tag)
[ "$(field skip)" = false ] || stop "$version is already published. Raise versionName and versionCode."
[ -z "$(git ls-remote --tags origin "refs/tags/$tag")" ] || stop "the tag $tag already exists on GitHub."

sh scripts/check-release-apk.sh "$apk"
built=$(git log -1 --format=%H -- "$apk")
git diff --quiet "$built" HEAD -- app/src app/build.gradle.kts app/proguard-rules.pro domain engine measure gradle ||
  stop "the app changed after the APK was built. Run make release and commit the APK."
sh scripts/check-signature.sh "$apk" || stop "run make release with the signing/ folder."

dist=$(mktemp -d)
trap 'rm -rf "$dist"' EXIT
name=$(field apk)
cp "$apk" "$dist/$name"
(cd "$dist" && shasum -a 256 "$name" > "$name.sha256")
# The matching CHANGELOG.md section, without its heading.
awk -v v="$version" '
  index($0, "## [" v "]") == 1 { on = 1; next }
  on && /^## / { exit }
  on { print }
' CHANGELOG.md > "$dist/notes.md"
grep -q '[^[:space:]]' "$dist/notes.md" || stop "CHANGELOG.md has no section for $version."
cat >> "$dist/notes.md" <<NOTES

## Install
1. Download **$name** below and open it. Allow your browser or file manager to install apps when asked.
2. Optional: connect root (Magisk, KernelSU, APatch) or Shizuku from Home.

Installed copies update from **Settings → Updates**. Verify the download with \`sha256sum -c $name.sha256\`.

Requires Android 8.0 or newer. Full history: [CHANGELOG.md](https://github.com/$repo/blob/main/CHANGELOG.md) · Support: [GitHub Sponsors](https://github.com/sponsors/c0d3h01)
NOTES

cat "$dist/notes.md"
echo
echo "This makes AndroidTweaker $version public, and installed copies will offer it."
printf 'Type %s to publish: ' "$version"
read -r answer || answer=
[ "$answer" = "$version" ] || stop "you didn't type $version."
gh release create "$tag" "$dist/$name" "$dist/$name.sha256" --repo "$repo" --target "$commit" \
  --title "AndroidTweaker $version" --notes-file "$dist/notes.md" --latest
