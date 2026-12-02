# Releasing

Installed copies of AndroidTweaker update themselves from the **latest stable GitHub release** (Settings → Updates, plus a daily background check). A release is therefore a contract: tag, version and APK must agree.

## Version scheme

- `versionName` in `app/build.gradle.kts` follows semantic versioning: `MAJOR.MINOR.PATCH`, with an optional pre-release suffix such as `3.2.0-beta.1`.
- `versionCode` must increase with every build you ship. Android refuses to "update" to an equal or lower code, and the updater verifies this too.
- The committed `app/release/androidtweaker.apk` always matches the source version (`make check-release`, enforced in CI).

## Cut a release

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts`.
2. `make check && make release`, then commit (including `app/release/androidtweaker.apk`) with a Conventional Commit message.
3. Tag and push:

   ```sh
   git tag -a v3.1.0 -m "AndroidTweaker 3.1.0"
   git push origin v3.1.0
   ```

The [Release workflow](../.github/workflows/release.yml) then checks that the tag equals `versionName`, runs every test and lint, builds the signed APK, and publishes `androidtweaker-<version>.apk` plus a `.sha256` file with notes generated from the commits since the previous tag.

- `vX.Y.Z` is published as the **latest** release; the updater offers it to everyone on an older version.
- `vX.Y.Z-suffix` is published as a **pre-release**; the updater ignores it, so it is safe for testers.

## How the updater decides

1. `GET https://api.github.com/repos/c0d3h01/AndroidTweaker/releases` (no token, no personal data).
2. Ignore drafts, pre-releases and tags that are not a stable semantic version; pick the newest version above the installed one that has an `.apk` asset and was not skipped by the user.
3. Download over HTTPS, compare the SHA-256 with GitHub's asset digest (or the `.sha256` asset), and confirm the APK is this package, has a higher `versionCode`, and is signed by the same certificate as the installed app.
4. Hand it to Android's package installer; the user confirms the install.

Signing: release builds use the key configured in `app/release.properties` (or your `local.properties` override). Every published release must use the same certificate, or installed apps cannot update in place.
