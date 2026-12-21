# Architecture

AndroidTweaker 3 is a rebuild of the app layer around unidirectional data flow, dependency injection and a pure domain module. The bundled shell engine (`app/src/main/assets/tweaker/`) is unchanged and remains the only code that touches kernel nodes.

```
┌──────────────────────────── :app (Android) ────────────────────────────┐
│ feature/*   Compose screens ── ViewModels (StateFlow<UiState>)         │
│      │                              │ actions                          │
│ app/        NavigationSuiteScaffold, type-safe routes, access sheet    │
│ ui/         theme (Material 3 + dynamic color), motion, components     │
│      ▼                              ▼                                  │
│ core/       engine ─ shell ─ data (DataStore, Room) ─ platform readers │
│             automation ─ monitor ─ notify                              │
│ BatteryMonitorService · TweakApplyService · BootReceiver · Tile · Widget│
└──────────────────────────────────┬─────────────────────────────────────┘
                                   │ depends on
┌──────────────────────── :domain (pure Kotlin/JVM) ─────────────────────┐
│ models · battery analysis & policies · profile/feature conf builders   │
│ typed EngineCommand + shell script builders · telemetry parsers · logs │
└────────────────────────────────────────────────────────────────────────┘
```

## Modules

| Module | Plugin | Owns |
| --- | --- | --- |
| `:domain` | `kotlin.jvm` | Everything that can be decided without Android: models, health/drain/quality maths, alert and session policies, report schedule, `features.conf`/profile conf generation, `EngineCommand` and dispatcher script text, telemetry parsing, log classification, legacy 2.x preference/JSON decoding. Tests run on the plain JVM in milliseconds. |
| `:app` | AGP 9 (built-in Kotlin), Compose, Hilt, KSP, Room | Android adapters, persistence, DI wiring, services, UI. |

The compiler enforces the boundary: `:domain` cannot import Android, so policies stay testable.

## Packages in `:app`

| Package | Owns |
| --- | --- |
| `app` | `AppRoot` (expressive navigation bar on phones and navigation rail from 600 dp, `NavHost`, snackbars, apply-failure dialog), `Route`/`TopLevel`, `AccessSheet`, `AppViewModel` |
| `feature/home` | Dashboard: battery glance, one-tap profile switch, quick actions, system glance |
| `feature/battery` | Battery screen (hero dial, live tiles, Live/Health/Usage/History panels) and Alerts & monitor settings |
| `feature/tune` | Profiles (per-profile groups, presets, limits, boot reapply) and Features (charging, thermal, doze, maintenance, bloat, display, network, per-app modes), app picker |
| `feature/device` | Device overview and the live hardware monitor |
| `feature/settings` | Settings (shell access, updates, theme, dynamic color, pure black, haptics, notifications, sponsor link), Logs, Diagnostics (including the last on-device crash) |
| `core/shell` | `RootShell` (one `su` session), `ShizukuShell`, and `ShellAccess` — the single place that picks a backend and publishes `AccessMode` |
| `core/engine` | `EngineFiles` (versioned extraction), `TweakEngine` (serialized dispatcher runs, Shizuku staging), `TuningController` (one mutation gate, events for the UI) |
| `core/data` | Typed JSON DataStores with one-shot migrations from 2.x SharedPreferences; Room `battery_history.db` with a one-shot import of the 2.x JSON history |
| `core/platform` | `BatteryReader`, `HardwareReader`, `SystemStatusReader`, `UsageReader`, `AppCatalog` |
| `core/automation` | Monitor-owned charging hold, screen-off automation and Smart switching (`SmartSwitching` runs the pure `AutoProfilePolicy` from `:domain`) |
| `core/monitor` | `MonitorLauncher` — start/stop and lifecycle status of the foreground monitor |
| `core/notify` | Channels (IDs unchanged), battery/alarm/report rendering, activity notices |
| `core/update` | `UpdateManager` (GitHub releases by channel → download → SHA-256 + same-signer check → `PackageInstaller`), daily `UpdateCheckWorker`, install receiver |
| `ui/theme`, `ui/components`, `ui/text` | Design system and enum → string-resource mapping |

## Data flow

**Reading state.** Repositories expose `Flow`s; ViewModels `combine` them into one immutable `UiState` and `stateIn(WhileSubscribed(5s))`. Live sources (battery, hardware) are cold `flow { while(true) … }` loops, so polling stops automatically when the screen leaves composition — no manual lifecycle loops.

**Changing state.** Screens call an actions interface (`BatteryActions`, `TuneActions`, `HomeActions`) that the ViewModel implements and previews/tests fake. Every privileged mutation goes through `TuningController`:

```
UI action → TuningController (busy gate, access + primary-user checks)
          → TweakEngine (mutex, writes features.conf / <profile>.conf, Shizuku staging)
          → Shell (RootShell | ShizukuShell) → bundled dispatcher.sh
          → EngineResult → selection confirmed on success → TuningEvent → snackbar / dialog
```

Feature switches are filtered by `TuningAccess.allowedChanges` against the live backend before they are persisted, then pushed to the engine with a 350 ms debounce.

**Updates.** `UpdatePolicy` in `:domain` picks the newest eligible stable or beta release above the installed version and build number; the app verifies and installs it only after the user taps. See [releasing](../releasing.md).

**Background.** `BatteryMonitorService` is event driven (battery/screen broadcasts and DataStore changes wake it; timers only when `monitorRefreshDelayMs` asks). Each tick: read → `SessionTracker` → Room → `BatteryAlertPolicy` → `ReportSchedule` → notification/widget → charging and screen-off automation → Smart switching. Smart switching applies profiles with `confirm = false`, so the user's confirmed profile (used for boot reapply) stays the base it returns to.

## UI system

- Material 3 (Compose BOM 2026.11) with an "instrument panel" brand scheme (tuner-dial lime on graphite), optional dynamic color, light/dark/system and pure-black OLED mode.
- `NavigationSuiteScaffold` gives a bottom bar on phones and a rail on tablets/foldables; content is width-capped at 840 dp.
- The UI follows Material 3 Expressive: `MaterialExpressiveTheme`, the emphasized type styles, Material shapes for icon containers (`ui/components/Shapes.kt`), shape morphs on state changes, connected button groups and the loading indicator.
- Motion uses spring tokens only (`MaterialTheme.motionScheme`, mirrored in `ui/theme/Motion.kt` for transition lambdas): sprung gauges, odometer-style `RollingText`, connected button groups, fade-through between tabs, shared-axis slide for detail screens, press-scale on every tappable surface, and haptic ticks that respect the user's setting.
- Interactive instruments: `DialGauge`, `RingGauge`, `LinearMeter`, `AreaChart` (press-and-drag scrubbing with a live readout), `Sparkline`, `SegmentBar`, per-core animated bars.

## Rules for contributors

- Put a calculation in `:domain` if it does not need Android. Add a JVM test next to it.
- Screens render `UiState` and call actions; they never touch stores, shells or the engine.
- All privileged work goes through `TuningController` or (for background automation) `TweakEngine` with a `Shell` from `ShellAccess`. Root is requested only by a user action (connecting, or tapping something that needs root) or an authorized boot reapply. Once granted, `ShellAccess.restore()` quietly reopens the session on later process starts (app, monitor); a denial clears the remembered consent.
- User-facing text lives in `res/values/strings*.xml`; map domain enums in `ui/text/Labels.kt`.
- Bump `TweakEngine.ENGINE_VERSION` when bundled scripts change.

See [compatibility contracts](compatibility.md) and the [engine asset guide](engine-assets.md).
