# Repository guidelines

AndroidTweaker is a Kotlin and Jetpack Compose Material 3 app that tunes Android through a bundled engine written in Rust.

- `:domain` (`domain/src/main/kotlin/`): pure Kotlin/JVM models, policies, parsers and engine command text. No Android imports.
- `:app` (`app/src/main/java/com/c0d3h01/androidtweaker/`): `feature/` screens and ViewModels, `core/` infrastructure, `ui/` design system, `app/` navigation.
- `engine/`: the Rust engine that runs on the phone. Gradle builds it into the APK as `libtweaker.so`.
- `measure/`: the Rust library that the app loads for its own measuring (`libmeasure.so`). `:domain` calls it through `Native`.

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before adding a package or touching anything under its *Compatibility rules*. Coding rules, release steps and PR conventions are in [CONTRIBUTING.md](CONTRIBUTING.md); follow them.

## Commands

| Command | Use |
| --- | --- |
| `make doctor` | Check the JDK and Android SDK |
| `make check` | Quick JVM tests and engine script tests; run before every commit |
| `make check-all` | Adds the Robolectric screen rendering tests, as CI does |
| `./gradlew :domain:test --tests '*.ProfileTest'` | Run one test class |
| `make debug` | Build the debug APK |
| `make baseline-profile` | Record the code Android prepares for a fast start; needs a rooted emulator. Run it after large screen changes |
| `make release` | Build the signed APKs into the ignored `app/release/` |

## Easy to get wrong

- **Changes that alter the APK** (app or domain sources, resources, assets, dependencies, build configuration) must bump `versionCode` in the same pull request. Docs, tests and tooling don't need this. Never commit an APK: `make publish` builds and uploads it.
- **Releases are published by hand** with `make publish`, which only the maintainer runs. Bump `versionName` only for user-visible changes, with a matching `CHANGELOG.md` section.
- **Engine changes** need a `TweakEngine.ENGINE_VERSION` bump, so that Settings and diagnostics show which engine runs.
- **Root Android components** keep their 2.x class names, because installed copies depend on them.
- **Unit tests can't prove hardware behavior.** For engine, charging or boot changes, say whether you tested on a rooted device.
- **Pull requests are rebase-merged.** Every commit lands on `main`, so keep each one focused with its own Conventional Commit message.
