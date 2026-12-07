# Releasing AndroidTweaker

| Branch | Version name | GitHub release | In-app audience |
| --- | --- | --- | --- |
| `main` | `X.Y.Z` | Latest stable | Stable and beta users |
| `beta` | `X.Y.Z-beta.N` | Prerelease | Users with beta updates enabled |

Both channels use the same Android package and signing certificate. One installation can follow either channel in **Settings → Updates → Beta updates**. Stable builds default to stable updates and manually installed beta builds default to beta updates. An explicit choice persists across updates. Turning off beta updates waits for a stable version that can upgrade the installed build. Android keeps the existing installation until then.

## Cut a release

1. Start your PR from the intended release branch. For beta releases, bring in any changes that landed on `main` since the last beta.
2. Set `versionName` and `versionCode` in `app/build.gradle.kts`. Use a build number greater than every published stable **and** beta APK. For example, `3.4.0-beta.1` can use 331, `3.4.0-beta.2` can use 332, and `3.4.0` can use 333 if no other build has used those numbers.
3. Add a matching `## [X.Y.Z] — date` or `## [X.Y.Z-beta.N] — date` entry in `CHANGELOG.md`, run `make check && make release && make check-release`, and include the signed `app/release/androidtweaker.apk` in the PR.
4. Rebase-merge into `beta` for early testing or into `main` for stable. To promote a beta, open a PR with its changes into `main`, remove the `-beta.N` suffix, and assign a fresh build number. Merge the stable changes back into `beta` before the next beta. A stable version on `beta` is a sync point and skips publication.

The [Release workflow](../.github/workflows/release.yml) validates the target branch and published version history, tests and signs the APK, and creates the matching tag and GitHub release on the exact build commit. New releases include `androidtweaker-<version>-build.<code>.apk` and its matching `.sha256` file. GitHub keeps beta releases off its latest stable link.

Use **Actions → Release → Run workflow** on `main` or `beta` to retry a missed release. Published tags are immutable in the workflow. When a release already exists, the run leaves its assets intact. If an incomplete draft remains, resolve it on GitHub before retrying.

## How the app updates

1. Query the public GitHub Releases API and read all release pages. Ignore drafts and offers the user skipped.
2. Match the tag and GitHub release type. Stable installs see stable releases. Beta updates also allow published `-beta.N` prereleases. An offer needs a newer version name and, when included in the asset name, a higher Android build number. Older stable APK names remain supported.
3. Download over HTTPS and verify the available SHA-256. The app verifies the package, signing certificate, and Android build number before opening the system installer for user confirmation.

Signing uses the release key configured in `app/release.properties` or `local.properties`. The release workflow verifies that the APK uses AndroidTweaker’s existing release certificate.
