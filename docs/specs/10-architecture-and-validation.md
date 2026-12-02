# Architecture, persistence and validation

## Ownership and data flow

Two Gradle modules: pure `:domain` (models, policies, conf/command builders) and the Android `:app` (Compose Material 3, Hilt, DataStore, Room). MainActivity hosts AppRoot; feature ViewModels expose immutable UI state; TuningController serializes every privileged mutation through TweakEngine. BatteryMonitorService owns background sessions, alarms, report checks, widget updates and ChargingAutomation ticks.

BatteryManager/broadcast/readable sysfs → BatteryReading → foreground monitor → samples/completed sessions → BatteryHistoryRepository (Room) → battery UI, health/drain estimates and exports. Separately, UI feature/profile changes → preferences/generated configuration → TweakEngine → ShellAccess runner → extracted dispatcher → device settings/nodes and log output.

There is no cloud battery analysis service, standalone root daemon or Magisk module requirement. The public battery reader and privileged hardware/tuning pipeline are distinct; connecting root does not rewrite BatteryReader's data-source policy.

## Persisted state

Typed DataStores persist battery settings, global toggles/package lists, profile selection/boot behavior and per-profile overrides (migrated once from the 2.x SharedPreferences); Room stores samples and sessions. Shell configuration is generated in `:domain`. Engine assets are versioned; bundled-script changes require an ENGINE_VERSION bump so installed copies refresh. In-memory service sessions and enforcement flags are not durable event logs.

## Build and release

Use JDK 17 and Android SDK API 36 with the Gradle wrapper. `make doctor` checks tools; `make check` runs JVM tests and shell checks, including the charging simulation. `make release` stages a signed APK at `app/release/androidtweaker.apk`, using shared development signing properties with local overrides. Distribution requires an appropriate private signing identity; upgrades require certificate compatibility. Refer to the app developer guide for signing values, not this document.

## Required validation matrix

| Scenario | Evidence needed |
| --- | --- |
| Stock non-root, no optional grants | Battery/device usable, no root prompt, unavailable fields honest |
| Notifications denied/channel blocked | Clear monitor state, no claim that alerts will be delivered |
| Usage Access revoked | Empty/permission state; no fabricated per-app drain |
| Root denied or Shizuku dies | Public features remain usable; command failure is visible |
| Charging rules on supported rooted device | Physical read-back, actual hold/release, hysteresis and restoration |
| No supported charging node | Unsupported/failure result; no successful-protection claim |
| Screen off / unplug / charge hold | Correct session transitions and bounded sampling overhead |
| Process death / force-stop / reboot | Explicit data gaps and interrupted-hold recovery |
| Export / delete while active | Parseable files, documented scope and session behavior |
| Multiple OEMs and API levels | Device-specific results recorded, not inferred from emulator success |

Existing JVM tests cover battery calculations, monitor policy, features, profile/command handling, device parsing and shell-access logic. Shell charging tests simulate node behavior. Neither demonstrates physical charger compatibility. No physical-device verification was performed as part of writing these specs.

## Sources

[AppViewModel.kt](../../app/src/main/java/com/c0d3h01/androidtweaker/app/AppViewModel.kt), [TweakEngine.kt](../../app/src/main/java/com/c0d3h01/androidtweaker/core/engine/TweakEngine.kt), [JVM tests](../../app/src/test/java/com/c0d3h01/androidtweaker), [Makefile](../../Makefile), [app developer guide](../../app/README.md).
