# Architecture

AndroidTweaker has two layers. A Kotlin app decides *what* to change, and a bundled engine written in Rust is the only code that touches kernel nodes.

```
┌─────────────────────────── :app (Android) ───────────────────────────┐
│ feature/*  Compose screens ── ViewModels (StateFlow<UiState>)         │
│ core/      engine · shell · data · platform · automation · monitor    │
│ ui/        Material 3 Expressive theme, motion, components            │
└───────────────┬───────────────────────────────────┬──────────────────┘
                │ depends on                        │ runs
┌───────────────▼──────────────┐   ┌────────────────▼─────────────────┐
│ :domain (pure Kotlin/JVM)    │   │ engine/ (Rust, libtweaker.so)    │
│ models, policies, analysis,  │   │ profiles, charging, actions      │
│ conf and command builders    │   │ → sysfs, procfs, settings, cmd   │
└──────────────────────────────┘   └──────────────────────────────────┘
```

## Modules

- **`:domain`**: everything that doesn't need Android. Models, battery health and drain maths, alert and Smart switching policies, update policy, `features.conf` and profile conf generation, `EngineCommand` text, telemetry parsers and legacy 2.x decoders. Tests run on the plain JVM.
- **`:app`**: Android adapters, persistence, dependency injection (Hilt), services and the UI.

`:domain` can't import Android, so the compiler keeps policies testable.

## Inside `:app`

| Package | Owns |
| --- | --- |
| `app` | Navigation bar on phones, rail from 600 dp, routes, access sheet |
| `feature/*` | Home, Battery, Tweaks, Device and Settings screens with their ViewModels |
| `core/shell` | `ShellAccess` picks root (`RootShell`) or Shizuku (`ShizukuShell`) |
| `core/engine` | `TuningController` gates every change; `TweakEngine` runs the engine; `DeviceLedger` saves what still has to be undone |
| `core/data` | Typed JSON DataStores and the Room battery history database |
| `core/platform` | Battery, hardware, system status, usage and app readers |
| `core/automation` | Charging holds, screen-off automation and Smart switching |
| `core/monitor`, `core/notify` | The foreground battery monitor and its notifications |
| `core/update` | Daily stable-release check, download, SHA-256 and signer check, install |
| `ui/` | Theme, shared components and enum-to-string mapping |

## How a tweak is applied

```
Tap in the UI
  → TuningController   one change at a time; checks access and primary user
  → TweakEngine        writes features.conf / <profile>.conf, holds a mutex
  → Shell              root session, or the ADB shell through Shizuku
  → libtweaker.so      detects hardware, runs the profile, then features
  → summary line       written / unchanged / missing / failed → shown in the app
```

Feature switches are filtered against what the connected backend allows before they're saved, then sent to the engine after a 350 ms debounce. Root-only commands are refused for Shizuku both in Kotlin and by the engine.

**Background.** `BatteryMonitorService` wakes on battery and screen broadcasts. Each tick records history, checks alarms and reports, updates the notification and widget, then runs charging rules and Smart switching. With app rules, Smart switching also looks at the app on screen every four seconds, without the rest of the tick. Smart switching applies profiles without confirming them, so the profile you picked stays the one restored at boot. `TweakApplyService` reapplies that profile after a reboot.

**Temporary changes.** Android can end the app's process while a change stays on the phone. Anything the app has to undo later is therefore written to `DeviceLedger` *before* the change, and removed only after the undo worked. Don't keep such state in a field.

## The engine

```text
engine/src/
├── main.rs        commands and exit codes
├── engine.rs      safe writes, group gates, log, record of the original values
├── device.rs      CPU clusters, GPU and their frequency steps
├── profile.rs     the three profiles, one function per group
├── priority.rs    process priorities
├── charging.rs    charging holds
├── actions.rs     features, doze, display, network, apps, cleanup, thermal
├── tools.rs       Android's own commands and system properties
└── conf.rs        reads the app's KEY=value files
```

The engine is a program that runs once per command and exits; there is no daemon. It reads and writes kernel files, priorities and properties itself, and starts another program only for what an Android service owns (`cmd`, `dumpsys`, `wm`). Commands that don't depend on each other run side by side.

Each group in `profile.rs` lists its nodes with the values for Battery, Balanced and Performance next to each other. `Engine::write` skips nodes that are missing, read-only or already right, and saves the first value it sees in this boot before it changes anything. What each group does is in [TWEAKS.md](TWEAKS.md).

`engine/build.sh` builds it for every ABI, and Gradle packages it as `libtweaker.so`. Android only unpacks files that are named like a library, and only to a folder where root and the ADB shell can run them. Configuration, log and records stay in app-private storage; for Shizuku, which can't read those, the configuration is copied to a temporary folder.

## Compatibility rules

3.x upgrades 2.x installs in place, so these must not change without a migration:

- Application ID `com.c0d3h01.androidtweaker` and the signing certificate.
- Component class names (`MainActivity`, `BootReceiver`, `BatteryMonitorService`, `TweakApplyService`, `BatteryTileService`, `BatteryWidgetProvider`), the `extra.SCREEN` deep link and the monitor and boot intent actions.
- Notification IDs and channel IDs.
- Engine files: `tweaks.log`, `custom/features.conf`, `custom/<profile>.conf`, the charging and refresh-rate restore files, and the names in the conf files. Conf files are rewritten before every command, so their text can change together with the engine.
- CSV export and JSON backup formats.

2.x preferences and JSON history are migrated once into DataStore and Room by mappers in `:domain`, covered by `LegacyMigrationTest` and `BatteryCodecTest`.

Coding rules that follow from this design are in [CONTRIBUTING.md](../CONTRIBUTING.md#making-a-change).
