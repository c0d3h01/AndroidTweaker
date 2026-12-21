# AndroidTweaker App

The `app` module builds a Kotlin and Jetpack Compose Material 3 APK for Android 8.0 (API 26) and later, targeting API 36 (compiled against 37.2). Pure logic lives in the sibling [`:domain`](../domain) module.

## Architecture

Read the [architecture guide](../docs/architecture/README.md). In short:

- **UI** — `app/AppRoot` hosts an adaptive `NavigationSuiteScaffold` with type-safe routes; each `feature/*` screen renders a `UiState` from its Hilt ViewModel and calls an actions interface.
- **Core** — `core/shell/ShellAccess` chooses root or Shizuku; `core/engine/TuningController` gates every privileged mutation and `TweakEngine` runs the bundled dispatcher; `core/data` persists typed DataStores and a Room history database.
- **Updates** — `core/update` checks GitHub releases daily, verifies downloads (SHA-256, package, version, signer) and installs through `PackageInstaller` after the user confirms.
- **Background** — `BatteryMonitorService` records history, alarms and reports and runs charging/screen-off automation; `TweakApplyService` reapplies an authorized profile after boot.

Battery records, settings and logs stay on the device. Exports use the Android share sheet. App usage needs the optional Usage Access grant.

Software charging holds require a running monitor and root. Pausing the monitor restores the nodes AndroidTweaker changed. If Android force-stops the app during a hold, reconnect root and restart monitoring with charging rules disabled to restore them.

## Release signing

`./gradlew :app:assembleRelease` creates the optimized APK. By default, release builds use the shared development key configured in `app/release.properties`. `make release` stages the signed APK. To use your own signing key, override these values in the ignored root `local.properties`:

```properties
KEYSTORE_FILE=/path/to/your-release.keystore
KEYSTORE_PASSWORD=your-store-password
KEY_ALIAS=androidtweaker
KEY_PASSWORD=your-key-password
```

`make release` writes `app/release/androidtweaker.apk`, signed with the project key (certificate SHA-256 `18:D6:52:77…:46:C5`), the same key as the published releases. If Android says "App not installed", run `make install-doctor` with the phone connected over ADB: it compares the built APK with the installed copy and names the cause (different key, or a downgrade). Use a private key for distribution. In-place upgrades require the same package ID and a compatible signing certificate.

## Verification

Run `make check` for the quick domain and app JVM tests, shell syntax and the simulated charging policy, and `make check-all` to add the screen rendering tests that CI runs. On a device: confirm the 2.x settings and history survive an in-place upgrade; the Device screen loads without a privilege prompt; the monitor notification and Pause action work in the background; privileged changes apply with root and are refused cleanly for Shizuku (ADB); reboot reapply works with direct root.
