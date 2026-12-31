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

Releases publish from `main` only. Every release is a stable `X.Y.Z`; old `-beta.N` prereleases stay on GitHub for history.

```mermaid
flowchart TD
    merge["Rebase-merge<br/>into main"] --> checks("Android checks<br/>pass?")
    checks -->|no| fix["Fix on main"]
    checks -->|yes| version("New<br/>versionName?")
    version -->|no| stop["Nothing published"]
    version -->|yes| build["Build and sign"]
    build --> cert("Certificate and<br/>version match?")
    cert -->|no| fail["Stop"]
    cert -->|yes| publish["Tag and GitHub release<br/>with .sha256"]
```

1. Follow *Changes that alter the APK* above. The new `versionCode` must beat every published APK, old betas included.
2. Run `make check && make check-release`.
3. Rebase-merge into `main`. Once Android checks pass there, a new `versionName` starts the [Release workflow](.github/workflows/release.yml): it checks the version against published history, builds and signs the APK, checks its certificate, then creates the tag and GitHub release with a `.sha256` file. To retry a missed release, run it from **Actions → Release** on `main`.

Installed copies read the GitHub Releases API, offer only the newest stable release with a higher version and build number, verify the SHA-256, package and signer, and install after the user confirms.

Signing keys live in the ignored `signing/` folder. `make release` signs with the private key in `signing/new`, linked to the old key so that installed copies can update; `scripts/sign-release.sh` explains how. Debug and preview builds use the old key, or your own debug key without it. A debug build can't replace an installed release that has the new key.

GitHub gets the keys from the Actions secret `SIGNING_KEYS`. Set it again after any change in the folder:

```sh
COPYFILE_DISABLE=1 tar -cz -C signing . | base64 | gh secret set SIGNING_KEYS
```

Preview builds on pull requests use only the old key, from the optional secrets `SIGNING_KEYSTORE` (the keystore in Base64) and `SIGNING_PROPERTIES` (the text of `signing/release.properties`). To sign with your own key, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` in the ignored root `local.properties`. If Android says "App not installed", run `make install-doctor` with the phone on ADB: it names the cause (a different key or a downgrade).

## Reports

- Bugs and feature requests: [issues](https://github.com/c0d3h01/AndroidTweaker/issues/new/choose). Attach the Diagnostics share.
- Security problems: private reporting, as described in [SECURITY.md](SECURITY.md).
- Added code, fonts or images must be compatible with MIT redistribution. Record them in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
