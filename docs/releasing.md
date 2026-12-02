# Releasing

Installed copies of AndroidTweaker update themselves from the **latest stable GitHub release** (Settings → Updates, plus a daily background check). A release is therefore a contract: tag, version and APK must agree.

## Version scheme

- `versionName` in `app/build.gradle.kts` follows semantic versioning: `MAJOR.MINOR.PATCH`, with an optional pre-release suffix such as `3.2.0-beta.1`.
- `versionCode` must increase with every build you ship. Android refuses to "update" to an equal or lower code, and the updater verifies this too.
- The committed `app/release/androidtweaker.apk` always matches the source version (`make check-release`, enforced in CI).

## Cut a release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`, run `make check && make release`, and add a `## [X.Y.Z] — date` section to `CHANGELOG.md`.
2. Open a pull request and rebase-merge it into `main`.

That's all. When the version change lands on `main`, the [Release workflow](../.github/workflows/release.yml) sees that `vX.Y.Z` has no release yet. It runs every test and lint check, builds and signs the APK, creates the `vX.Y.Z` tag on that commit, and publishes `androidtweaker-X.Y.Z.apk` with a `.sha256` file. The notes come from the matching `CHANGELOG.md` section.

Other ways in:
- **Push a tag** `vX.Y.Z` matching `versionName`. The workflow checks they agree, then publishes.
- **Actions → Release → Run workflow** publishes the current `main` version if it is missing, for example after a GitHub outage swallowed the push event.

A version that already has a release is never republished, so documentation-only merges are harmless.

- `X.Y.Z` is published as the **latest** release; the updater offers it to everyone on an older version.
- `X.Y.Z-suffix` is published as a **pre-release**; the updater ignores it, so it is safe for testers.

## How the updater decides

1. `GET https://api.github.com/repos/c0d3h01/AndroidTweaker/releases` (no token, no personal data).
2. Ignore drafts, pre-releases and tags that are not a stable semantic version; pick the newest version above the installed one that has an `.apk` asset and was not skipped by the user.
3. Download over HTTPS, compare the SHA-256 with GitHub's asset digest (or the `.sha256` asset), and confirm the APK is this package, has a higher `versionCode`, and is signed by the same certificate as the installed app.
4. Hand it to Android's package installer; the user confirms the install.

Signing: release builds use the key configured in `app/release.properties` (or your `local.properties` override). Every published release must use the same certificate, or installed apps cannot update in place.
