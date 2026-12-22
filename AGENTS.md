# Repository guidelines

AndroidTweaker is a Kotlin and Jetpack Compose Material 3 app that tunes Android through a bundled shell engine.

- `:domain` (`domain/src/main/kotlin/`): pure Kotlin/JVM models, policies, parsers and engine command text. No Android imports.
- `:app` (`app/src/main/java/com/c0d3h01/androidtweaker/`): `feature/` screens and ViewModels, `core/` infrastructure, `ui/` design system, `app/` navigation.
- `app/src/main/assets/tweaker/`: the shell engine that runs on the phone.

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) before adding a package or touching anything under its *Compatibility rules*. Coding rules, release steps and PR conventions are in [CONTRIBUTING.md](CONTRIBUTING.md); follow them.

## Commands

| Command | Use |
| --- | --- |
| `make doctor` | Check the JDK and Android SDK |
| `make check` | Quick JVM tests and engine script tests; run before every commit |
| `make check-all` | Adds the Robolectric screen rendering tests, as CI does |
| `./gradlew :domain:test --tests '*.ProfileTest'` | Run one test class |
| `make debug` | Build the debug APK |
| `make release` | Build and stage the signed `app/release/androidtweaker.apk` |

## Easy to get wrong

- **Changes that alter the APK** (app or domain sources, resources, assets, dependencies, build configuration) must bump `versionCode`, run `make release` and commit the rebuilt APK in the same pull request. Docs, tests and tooling don't need this.
- **A new `versionName` on `main` publishes a public release.** Bump it only for user-visible changes, with a matching `CHANGELOG.md` section.
- **Changed engine scripts** need a `TweakEngine.ENGINE_VERSION` bump, or existing installs keep the old copy.
- **Root Android components** keep their 2.x class names, because installed copies depend on them.
- **Unit tests can't prove hardware behavior.** For engine, charging or boot changes, say whether you tested on a rooted device.
- **Pull requests are rebase-merged.** Every commit lands on `main`, so keep each one focused with its own Conventional Commit message.
