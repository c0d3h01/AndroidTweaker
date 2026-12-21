# Repository Guidelines

## Project Structure

AndroidTweaker is a standalone Kotlin Android app with a Jetpack Compose Material 3 UI. There are two Gradle modules: `:domain` (pure Kotlin/JVM — models, policies, analysis, engine command and conf builders, legacy decoders) and `:app` (Android). In `app/src/main/java/com/c0d3h01/androidtweaker/`, `app/` holds navigation and the app shell, `feature/` holds screens and ViewModels (`home`, `battery`, `tune`, `device`, `settings`), `core/` holds infrastructure (`shell`, `engine`, `data`, `platform`, `automation`, `monitor`, `notify`, `di`, `common`), and `ui/` holds the design system (`theme`, `components`, `text`). Root Android components keep their 2.x class names. Read `docs/architecture/README.md` before adding a package. The APK bundles shell profiles and engine code from `app/src/main/assets/tweaker/`. Domain tests live in `domain/src/test/kotlin/`; Android/Robolectric tests (including screenshot rendering) in `app/src/test/java/`.

## Build, Test, and Run

Set `JAVA_HOME` to JDK 17 or newer and `ANDROID_HOME` to an SDK with platform `android-37.2` installed. Use the checked-in Gradle wrapper.

- `make doctor` checks the local toolchain.
- `make debug` builds the debug APK. Run `./gradlew :app:installDebug` with an ADB-connected device, then launch AndroidTweaker.
- `make check` runs the quick JVM unit tests and checks the bundled scripts with `sh -n`. `make check-all` adds the Robolectric screen rendering tests, as CI does, and `make docs-screenshots` renders the README images.
- `make release` stages a signed APK at `app/release/androidtweaker.apk`. `make install` builds and installs that release.

## Coding Style

Use two-space indentation in Kotlin sources and shell scripts. Use PascalCase for Kotlin types and screen composables, camelCase for other functions and properties, and snake_case for Android resource names. Use Android-compatible `#!/system/bin/sh` for bundled scripts and quote path expansions. Keep user-facing strings in `res/values/strings*.xml` and map domain enums to them in `ui/text/Labels.kt`. Screens render a `UiState` and call an actions interface; privileged work goes through `TuningController`/`TweakEngine`.

## Testing

Use JUnit 4 and name test classes `*Test`, such as `ProfileTest`. Put tests for pure logic in `:domain`. Run the quick JVM suite with `make test` (or everything with `make test-ui`) or filter with `./gradlew :domain:test --tests '*.ProfileTest'`. `ScreenshotTest` renders key screens to `app/build/outputs/roborazzi/` with Robolectric; it runs in CI and `make check-all`, not in `make check`. Add regression tests for behavior changes. No numeric coverage threshold is configured. For engine or boot changes, verify profile application, denied-root handling, and reboot reapplication on a rooted test device. Bump `TweakEngine.ENGINE_VERSION` when bundled scripts change so existing installs refresh their extracted copy.

## Release APK

The repository ships an installable build at `app/release/androidtweaker.apk`. Every change to app or domain sources, resources, assets or build configuration must, in the same commit or pull request:

1. bump `versionCode` (and `versionName` for user-visible changes) in `app/build.gradle.kts`;
2. run `make release` to rebuild and stage the signed APK from source;
3. commit the updated `app/release/androidtweaker.apk`.

`make check-release` (also run in CI) fails when the committed APK's versionCode differs from the source. Publishing follows the release branch: `main` publishes stable releases and `beta` publishes opt-in prereleases. See `docs/releasing.md`.

## Commits and Pull Requests

Merge pull requests with **rebase merge** so every commit lands on `main` separately, in order. Do not squash a pull request into one commit. Because each commit becomes permanent history, keep every commit focused and give it its own Conventional Commit message.

Follow the Conventional Commit style used in recent history, such as `fix: handle denied root access` or `feat(app): add battery alerts`. In PRs, summarize the user-visible change, link relevant issues, list verification performed, and attach screenshots for UI changes.
