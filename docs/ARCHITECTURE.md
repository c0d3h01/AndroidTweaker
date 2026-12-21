# Architecture

AndroidTweaker has two layers. A Kotlin app decides *what* to change, and a bundled shell engine is the only code that touches kernel nodes.

```
┌─────────────────────────── :app (Android) ───────────────────────────┐
│ feature/*  Compose screens ── ViewModels (StateFlow<UiState>)         │
│ core/      engine · shell · data · platform · automation · monitor    │
│ ui/        Material 3 Expressive theme, motion, components            │
└───────────────┬───────────────────────────────────┬──────────────────┘
                │ depends on                        │ runs
┌───────────────▼──────────────┐   ┌────────────────▼─────────────────┐
│ :domain (pure Kotlin/JVM)    │   │ assets/tweaker (POSIX shell)     │
│ models, policies, analysis,  │   │ dispatcher, profiles, actions    │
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
| `core/engine` | `TuningController` gates every change; `TweakEngine` extracts and runs the engine |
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
  → Shell              root session, or a staged copy for Shizuku
  → dispatcher.sh      detects hardware, runs the profile, then features
  → summary line       written / unchanged / missing / failed → shown in the app
```

Feature switches are filtered against what the connected backend allows before they're saved, then sent to the engine after a 350 ms debounce. Root-only commands are refused for Shizuku both in Kotlin and inside the shell.

**Background.** `BatteryMonitorService` wakes on battery and screen broadcasts. Each tick records history, checks alarms and reports, updates the notification and widget, then runs charging rules and Smart switching. Smart switching applies profiles without confirming them, so the profile you picked stays the one restored at boot. `TweakApplyService` reapplies that profile after a reboot.

## The engine

```text
assets/tweaker/
├── dispatcher.sh     entry point: load, detect, route commands
├── core/             safe writes, group gates, hardware detection, frequency steps
├── profiles/         battery.sh · balanced.sh · performance.sh
└── actions/          charging, doze, display, network, apps, cleanup, maintenance, thermal
```

Each profile file holds its real commands, top to bottom, so one mode can be read without following a value table. Every block sits behind `if want <group>`, which honours the groups you switched off. `write` skips missing nodes and records the first value it sees in a boot-scoped snapshot before changing anything. What each group does is in [TWEAKS.md](TWEAKS.md).

Saved overrides use POSIX `${NAME-default}`: a value from your `custom/<profile>.conf` wins, otherwise the inline default applies.

Root runs the engine from app-private storage. Shizuku stages the same tree in a temporary folder. Bump `TweakEngine.ENGINE_VERSION` whenever a script changes, so installed copies refresh.

## Compatibility rules

3.x upgrades 2.x installs in place, so these must not change without a migration:

- Application ID `com.c0d3h01.androidtweaker` and the signing certificate.
- Component class names (`MainActivity`, `BootReceiver`, `BatteryMonitorService`, `TweakApplyService`, `BatteryTileService`, `BatteryWidgetProvider`), the `extra.SCREEN` deep link and the monitor and boot intent actions.
- Notification IDs and channel IDs.
- Engine files: `tweaks.log`, `custom/features.conf`, `custom/<profile>.conf`, the charging restore files, and conf text that stays byte-compatible with 2.x.
- CSV export and JSON backup formats.

2.x preferences and JSON history are migrated once into DataStore and Room by mappers in `:domain`, covered by `LegacyMigrationTest` and `BatteryCodecTest`.

## Rules for contributors

- No Android needed? Put it in `:domain` with a JVM test.
- Screens render a `UiState` and call an actions interface. They never touch stores, shells or the engine.
- All privileged work goes through `TuningController`, or `TweakEngine` for background automation. Root is only requested after a user action or an authorized boot reapply.
- User-facing text lives in `res/values/strings*.xml`, mapped from domain enums in `ui/text/Labels.kt`.
- Scripts stay `/system/bin/sh`-compatible with quoted paths. Add a case to `app/src/test/shell/` for new commands.
