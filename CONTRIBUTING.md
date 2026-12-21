# Contributing

Thanks for helping. Start with the [architecture guide](docs/ARCHITECTURE.md): the code is split into a pure `:domain` module and the Android `:app` module (`feature/`, `core/`, `ui/`).

## Set up

JDK 17 or newer and an Android SDK with platform `android-37.2`. Set `JAVA_HOME` and `ANDROID_HOME`, then:

```sh
make doctor   # toolchain check
make check    # quick domain + app JVM tests and shell checks
make check-all  # adds screen rendering and navigation tests (run by CI)
make debug    # debug APK
```

## Making a change

- **Logic without Android** (calculations, policies, engine command text, parsers) belongs in `:domain`, with a JVM test next to it.
- **Screens** render a `UiState` and call an actions interface implemented by their ViewModel. They never touch stores, shells or the engine directly.
- **Privileged work** goes through `TuningController` (user actions) or `TweakEngine` with a `Shell` from `ShellAccess` (background automation). Root is only requested after a user action.
- **Strings** go in `res/values/strings*.xml`. Domain enums map to them in `ui/text/Labels.kt`.
- **Engine scripts** (`app/src/main/assets/tweaker/`) must stay `/system/bin/sh`-compatible, quote paths, and bump `TweakEngine.ENGINE_VERSION`. Add a case to `app/src/test/shell/` for new commands.
- **Installed-state contracts** (component names, intents, notification IDs, stored formats) are listed under *Compatibility rules* in [ARCHITECTURE.md](docs/ARCHITECTURE.md). Changing them needs a migration.

Style: two-space indentation, PascalCase types and composables, camelCase members, snake_case resources.

## Every app change ships an APK

In the same commit or pull request:

1. bump `versionCode` (and `versionName` for user-visible changes) in `app/build.gradle.kts`;
2. run `make release`;
3. commit the updated `app/release/androidtweaker.apk`.

CI fails if the committed APK's version doesn't match the source (`make check-release`).

## Pull requests

- Use Conventional Commits (`feat:`, `fix:`, `docs:`, `build:` …).
- Describe the user-visible change and link issues.
- List what you verified, attaching the screenshots CI renders (artifact *screenshots-and-reports*) for UI changes.
- For engine, charging or boot changes, record the rooted device you tested on (model, Android version, backend) and the observed result. Unit tests can't prove hardware behavior.
- Add a line to `CHANGELOG.md` under an *Unreleased* heading.

Pull requests are **rebase-merged**: every commit lands on `main` separately, so make each commit focused and give it its own Conventional Commit message. A version bump that lands on `main` publishes a release (see below).

## Releasing

Releases publish from `main` only. Every release is a stable `X.Y.Z`; old `-beta.N` prereleases stay on GitHub for history.

1. Set `versionName` and `versionCode` in `app/build.gradle.kts`. The build number must beat every published APK, old betas included.
2. Add a dated `## [X.Y.Z] — YYYY-MM-DD` entry to `CHANGELOG.md`.
3. Run `make check && make release && make check-release` and commit the signed `app/release/androidtweaker.apk`.
4. Rebase-merge into `main`. The [Release workflow](.github/workflows/release.yml) checks the version against published history, tests, builds and signs the APK, checks its certificate, then creates the tag and GitHub release with a `.sha256` file. To retry a missed release, run it from **Actions → Release** on `main`.

Installed copies read the GitHub Releases API, offer only the newest stable release with a higher version and build number, verify the SHA-256, package and signer, and install after the user confirms.

To sign with your own key, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` in the ignored root `local.properties`. If Android says "App not installed", run `make install-doctor` with the phone on ADB: it names the cause (a different key or a downgrade).

## Reports

- Bugs and feature requests: [issues](https://github.com/c0d3h01/AndroidTweaker/issues/new/choose). Attach the Diagnostics share.
- Security problems: private reporting, as described in [SECURITY.md](SECURITY.md).
- Added code, fonts or images must be compatible with MIT redistribution. Record them in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
