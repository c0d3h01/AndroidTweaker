# Releasing AndroidTweaker

Releases are published from `main` only. Every release is a stable `X.Y.Z` build; there is no beta channel. Older `-beta.N` prereleases stay on GitHub for history, but the app never offers them.

## Cut a release

1. Open your PR against `main`.
2. Set `versionName` and `versionCode` in `app/build.gradle.kts`. Use a build number greater than every published APK, including the old beta builds. For example, after `3.4.3` (build 344) the next release can use 345.
3. Add a matching `## [X.Y.Z] — date` entry in `CHANGELOG.md`, run `make check && make release && make check-release`, and include the signed `app/release/androidtweaker.apk` in the PR.
4. Rebase-merge into `main`. The release publishes from that commit.

The [Release workflow](../.github/workflows/release.yml) validates the version against published history, tests and signs the APK, and creates the matching tag and GitHub release on the exact build commit. New releases include `androidtweaker-<version>-build.<code>.apk` and its matching `.sha256` file.

Use **Actions → Release → Run workflow** on `main` to retry a missed release. Published tags are immutable in the workflow. When a release already exists, the run leaves its assets intact. If an incomplete draft remains, resolve it on GitHub before retrying.

## How the app updates

1. Query the public GitHub Releases API and read all release pages. Ignore drafts, prereleases and offers the user skipped.
2. Offer the newest stable release with a newer version name and, when included in the asset name, a higher Android build number. Older stable APK names remain supported. Installs of an old beta build move to the next stable release.
3. Download over HTTPS and verify the available SHA-256. The app verifies the package, signing certificate, and Android build number before opening the system installer for user confirmation.

Signing uses the release key configured in `app/release.properties` or `local.properties`. The release workflow verifies that the APK uses AndroidTweaker’s existing release certificate.
