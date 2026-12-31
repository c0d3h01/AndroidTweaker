# Contributing

Thanks for helping. Start with the [architecture guide](docs/ARCHITECTURE.md): the code is split into a pure `:domain` module and the Android `:app` module (`feature/`, `core/`, `ui/`).

## Set up

You need JDK 17 or newer and an Android SDK with platform `android-37.2` and an NDK. The engine also needs [Rust](https://rustup.rs); run `rustup toolchain install` in `engine/` once. `make` uses `JAVA_HOME` and `ANDROID_HOME`, and looks in the usual install locations when they're unset. If you run `./gradlew` directly, set them yourself.

```sh
make doctor     # check the toolchain
make check      # quick JVM tests and engine tests
make check-all  # adds screen rendering and navigation tests, as CI does
make debug      # build the debug APK
```

`make help` lists every target. On a phone connected over ADB, `./gradlew :app:installDebug` installs the debug build.

## Making a change

- **Logic without Android** (calculations, policies, engine command text, parsers) belongs in `:domain`, with a JVM test next to it.
- **Screens** render a `UiState` and call an actions interface implemented by their ViewModel. They never touch stores, shells or the engine directly.
- **Privileged work** goes through `TuningController` (user actions) or `TweakEngine` with a `Shell` from `ShellAccess` (background automation). Root is only requested after a user action or an authorized boot reapply.
- **Strings** go in `res/values/strings*.xml`. Domain enums map to them in `ui/text/Labels.kt`.
- **Tweaks** are the scripts in `engine/scripts/tweaks`; [SCRIPTS.md](docs/SCRIPTS.md) lists the helpers. Change kernel nodes only through them.
- **Engine changes** (`engine/`) bump `TweakEngine.ENGINE_VERSION` and come with a test in `engine/src/tests.rs`. Write kernel nodes with `Engine::write`, which records the old value and counts the result. Start another program only for what belongs to an Android service.
- **Installed-state contracts** (component names, intents, notification IDs, stored formats) are listed under *Compatibility rules* in [ARCHITECTURE.md](docs/ARCHITECTURE.md). Changing them needs a migration.

Style: two-space indentation, PascalCase types and composables, camelCase members, snake_case resources.

## Changes that alter the APK

If you change app or domain sources, resources, assets, dependencies or build configuration, do this in the same pull request:

1. Bump `versionCode` in `app/build.gradle.kts`.
2. For a user-visible change, also bump `versionName` and add a dated `## [X.Y.Z] — YYYY-MM-DD` section to `CHANGELOG.md`. The release notes are copied from that section.
3. Run `make release` and commit the updated `app/release/androidtweaker.apk`.

CI fails if the committed APK's version doesn't match the source (`make check-release`). Changes to docs, tests or tooling need none of this.

## Pull requests

- Use Conventional Commits (`feat:`, `fix:`, `docs:`, `build:` …).
- Describe the user-visible change and link issues.
- List what you verified, attaching the screenshots CI renders (artifact *screenshots-and-reports*) for UI changes.
- For engine, charging or boot changes, record the rooted device you tested on (model, Android version, backend) and the observed result. Unit tests can't prove hardware behavior.

Pull requests are **rebase-merged**: every commit lands on `main` separately, so keep each one focused and give it its own Conventional Commit message.

## Releasing

Releases are published by hand, from `main` and from a computer that has the signing keys. Every release is a stable `X.Y.Z`; old `-beta.N` prereleases stay on GitHub for history.

1. Follow *Changes that alter the APK* above, on `main` or before you merge into it. The new `versionCode` must beat every published APK, old betas included. Commit the APK that `make release` built last, after every change to the app.
2. Run `make check-all`, and install the APK on a phone with `adb install -r app/release/androidtweaker.apk`.
3. Push `main`. This publishes nothing.
4. Run `make publish` on `main`. It checks the version against published history, the APK's signature and that the app has not changed since the APK was built. Then it shows the release notes and asks you to type the version. Only then does it create the tag and the GitHub release, with a `.sha256` file.

Installed copies read the GitHub Releases API, offer only the newest stable release with a higher version and build number, verify the SHA-256, package and signer, and install after the user confirms.

Signing keys live in the ignored `signing/` folder. With it, Gradle signs every build, debug and preview too, with the private key in `signing/new` and links it to the old key in `signing/` (`LinkOldKey` in `app/build.gradle.kts`). So any build installs over any other build or release of the same app, as long as its `versionCode` is not lower. Keep both keys: without the old one, an APK can't install on Android 8. Without the folder, debug and preview builds use your own debug key and can't update ours, so send only APKs that `make preview` or `make release` built with it. To sign with your own key, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` in the ignored root `local.properties`. If Android says "App not installed", run `make install-doctor` with the phone on ADB: it names the cause (a different key or a downgrade).

## Reports

- Bugs and feature requests: [issues](https://github.com/c0d3h01/AndroidTweaker/issues/new/choose). Attach the Diagnostics share.
- Security problems: private reporting, as described in [SECURITY.md](SECURITY.md).
- Added code, fonts or images must be compatible with MIT redistribution. Record them in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
