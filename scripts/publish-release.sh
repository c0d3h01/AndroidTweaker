#!/bin/sh
# Builds the APK for every phone and those for one processor type, and publishes them on GitHub, where installed copies
# look for updates. It publishes nothing until you type the version. Usage: make publish
set -eu

apk=app/release/androidtweaker.apk
repo=c0d3h01/AndroidTweaker
stop() { echo "Not published: $*" >&2; exit 1; }
# Tracked files anywhere, and new files where the build would pick them up.
changes() {
  git status --porcelain --untracked-files=no
  git status --porcelain --untracked-files=all -- app domain engine measure gradle '*.kts' gradle.properties
}

[ "$(git branch --show-current)" = main ] || stop "switch to main first."
[ -z "$(changes)" ] || stop "commit or put aside your changes first."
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

# No APK is in the repository, so what goes out is always built from this commit.
make release || stop "the build failed."
[ -z "$(changes)" ] && [ "$(git rev-parse HEAD)" = "$commit" ] || stop "the sources changed during the build."
abis=$(python3 scripts/check-split-apks.py) || stop "see above."
sh scripts/check-signature.sh "$apk" || stop "run make release with the signing/ folder."
for abi in $abis; do
  sh scripts/check-signature.sh "app/release/androidtweaker-$abi.apk" || stop "run make release with the signing/ folder."
done

dist=$(mktemp -d)
trap 'rm -rf "$dist"' EXIT
name=$(field apk)
code=$(field code)
# Copies up to 3.2.0 take any APK named "androidtweaker", so only the universal one may be called that.
split() { echo "android-tweaker-$version-$1-build.$code.apk"; }
cp "$apk" "$dist/$name"
for abi in $abis; do cp "app/release/androidtweaker-$abi.apk" "$dist/$(split "$abi")"; done
(cd "$dist" && for file in *.apk; do shasum -a 256 "$file" > "$file.sha256"; done)
# The matching CHANGELOG.md section, without its heading.
awk -v v="$version" '
  index($0, "## [" v "]") == 1 { on = 1; next }
  on && /^## / { exit }
  on { print }
' CHANGELOG.md > "$dist/notes.md"
grep -q '[^[:space:]]' "$dist/notes.md" || stop "CHANGELOG.md has no section for $version."
cat >> "$dist/notes.md" <<NOTES

## Install
1. Download **$name** below and open it. It works on every phone. Allow your browser or file manager to install apps when asked.
2. Optional: connect root (Magisk, KernelSU, APatch) or Shizuku from Home.

Smaller downloads, if you know your phone's processor: **$(split arm64-v8a)** for almost every current phone, **$(split armeabi-v7a)** for old 32-bit ones, and x86_64 or x86 for emulators and Chromebooks. You can switch between them and the first one at any time.

Installed copies update from **Settings → Updates** and pick the right file themselves. Verify a download with \`sha256sum -c\` and the \`.sha256\` file of the same name.

Requires Android 8.0 or newer. Full history: [CHANGELOG.md](https://github.com/$repo/blob/main/CHANGELOG.md) · Support: [GitHub Sponsors](https://github.com/sponsors/c0d3h01)
NOTES

cat "$dist/notes.md"
echo
echo "This makes AndroidTweaker $version public, and installed copies will offer it."
printf 'Type %s to publish: ' "$version"
read -r answer || answer=
[ "$answer" = "$version" ] || stop "you didn't type $version."
gh release create "$tag" "$dist"/*.apk "$dist"/*.apk.sha256 --repo "$repo" --target "$commit" \
  --title "AndroidTweaker $version" --notes-file "$dist/notes.md" --latest
