# Architecture

AndroidTweaker has two layers. A Kotlin app decides *what* to change, and a bundled engine written in Rust is the only code that changes kernel nodes. A second Rust part, `measure`, runs inside the app and does its measuring.

```mermaid
flowchart TD
    subgraph app [":app (Android)"]
        ui["ui/<br/>theme and components"]
        feature["feature/*<br/>Compose screens and ViewModels"]
        core["core/*<br/>engine, shell, data, platform,<br/>automation, monitor, update"]
    end
    domain[":domain (Kotlin/JVM, no Android)<br/>models, policies, analysis,<br/>conf and command text"]
    engine["engine/ (Rust, libtweaker.so)<br/>profiles, charging, actions"]
    measure["measure/ (Rust, libmeasure.so)<br/>battery meter and analysis,<br/>settings, updates, kernel file reader"]
    device["sysfs, procfs, settings, cmd"]
    feature --> ui
    feature --> core
    feature --> domain
    core --> domain
    core -->|runs through a shell| engine
    domain -->|calls through JNI| measure
    engine --> device
    measure -->|only reads| device
```

## Modules

- **`:domain`**: everything that doesn't need Android. Models, battery health and drain maths, alert and Automatic (`SmartSwitching`) policies, update policy, `features.conf` and profile conf generation, `EngineCommand` text, telemetry parsers and legacy 2.x decoders. Tests run on the plain JVM.
- **`:app`**: Android adapters, persistence, dependency injection (Hilt), services and the UI.

`:domain` can't import Android, so the compiler keeps policies testable.

## Inside `:app`

| Package | Owns |
| --- | --- |
| `app` | Tabs at the bottom on phones and at the side from 600 dp, routes, page transitions, access sheet |
| `feature/*` | Home, Battery, Tweaks, Device and Settings screens with their ViewModels |
| `core/shell` | `ShellAccess` picks root (`RootShell`) or Shizuku (`ShizukuShell`) |
| `core/engine` | `TuningController` gates every change; `TweakEngine` runs the engine; `DeviceLedger` saves what still has to be undone |
| `core/data` | Typed JSON DataStores and the Room battery history database |
| `core/platform` | Battery, hardware, system status, usage and app readers, and the switch between launcher icons |
| `core/automation` | Charging holds, screen-off automation `SmartSwitching`, which the app calls Automatic, and `SleepAutomation`, which puts apps to sleep |
| `core/monitor`, `core/notify` | `BatteryMonitor` does the work of each reading, `BatteryMonitorService` in the root package keeps it running; and the notifications |
| `core/live` | `LiveSource` reads live values; `OverlayWindow` and `WidgetPainter` show them above other apps and on the home screen; `WidgetButtons` runs what a widget button says |
| `core/update` | Daily stable-release check, download, SHA-256 and signer check, install |
| `ui/` | Theme, shared components and enum-to-string mapping. `Page` frames every screen, `Stage` holds sheets, menus, questions and messages, and `Bloom` draws the seed patterns that `:domain` lays out |

### Where to find a screen or a component

One file holds one page or one kind of component. Look here first, and put new code beside its kind.

| To change | Look in |
| --- | --- |
| Tabs, routes, page transitions | `app/Routes.kt`, `app/AppNavigation.kt`, `app/Pages.kt` |
| Home | `feature/home` |
| Tweaks: the tiles and what each needs | `feature/tune/TuneScreen.kt` |
| Tweaks: one page | `feature/tune/pages/`: `ChargingPage`, `HeatPage`, `PhonePages` (standby, display, network), `AppPages` (app modes, remove apps), `CleanupPage`. `FeatureScreen` frames them, `FeatureRows` holds the rows they share |
| Automatic and app rules | `feature/tune/automatic/`: `SmartScreen`, `AppRulesScreen` |
| Sleeping apps | `feature/tune/sleep/SleepingAppsScreen`; the decisions are in `measure/src/sleep.rs` |
| Limits and groups of a mode | `feature/tune/advanced/`: `AdvancedScreen`, `GroupsScreen` |
| Overlay and widget settings | `feature/live/`: `LiveScreen` (the page and the overlay), `WidgetsTab` (widgets in groups), `WidgetScreen` (one widget), `LiveOptions` (what both share), `LiveStyles` and `LivePreviews` (pictures to choose from) |
| How the overlay and widgets look | `ui/live/`: `LiveBoard` (layout and drawing), `ButtonBoard` (widgets with buttons), `BoardPaint` (colors) |
| Ready-made designs | `LivePreset.kt` in `:domain` |
| Battery | `feature/battery/`: one file for each tab, `LivePanel`, `HealthPanel`, `UsagePanel` and `HistoryPanel`; the alarms in `BatteryAlertsScreen` |
| Scripts | `feature/scripts/`: `ScriptsScreen` (the list), `ScriptScreen` (one script), `ScriptEditor`, `ScriptReview` (what the check found), `ScriptSheets` (questions), `ScriptsState` (what the screens show and ask for) |
| Settings | `feature/settings/`; the icon and the pattern in `look/`, logs and diagnostics in `logs/` |
| Device, the guide | `feature/device`, `feature/guide` |
| Page frame, top bar, tabs in a page, headings, a picture beside numbers | `ui/components/page/`: `Page`, `PageTabs`, `Hero`, `Section` |
| Rows, tiles, sliders, sentences with choices | `ui/components/rows/`: `Rows`, `Cells`, `SliderRow`, `Sentence`, `AppIcon`, `LogText` |
| Buttons, switches, choices, search, touch | `ui/components/controls/`: `Buttons`, `SeedControls`, `Chips`, `Pick`, `SearchField`, `Touch`, `Spinner`, `Done` |
| What a page needs: nothing, Shizuku or root. Nothing is hidden: what the phone can't use is faded and names its need | `ui/components/Access.kt`; the sheet that explains it is `app/AccessSheet.kt` |
| Sheets, questions, menus, messages, help | `ui/components/sheets/`: `Sheet`, `Menu`, `Stage`, `HelpSheet` |
| Charts, numbers and meters | `ui/components/charts/`: `Charts`, `Stats`, `DotMeter` |
| Flowers and seeds | `ui/components/flower/`: `Bloom`, `BatteryFlower`, `DrawSeed`, `SeedIcon` |
| Colors, type, shapes, motion | `ui/theme` |
| Names of modes, states and units | `ui/text/`: `TuningLabels`, `BatteryLabels`, `LiveLabels`, `ScriptLabels`, and `Labels` for the rest |

Services, receivers and tiles stay in the root package, because installed copies know them by that name (`UpdateInstallReceiver` is the one exception, in `core/update`). Keep them thin: their work belongs in `core/`.

## How a tweak is applied

```mermaid
sequenceDiagram
    actor User
    participant VM as ViewModel
    participant TC as TuningController
    participant SA as ShellAccess
    participant TE as TweakEngine
    participant E as libtweaker.so
    User->>VM: Tap Apply
    VM->>TC: apply(profile)
    Note over TC: One change at a time
    TC->>SA: obtain(requireRoot)
    SA-->>TC: Root or Shizuku shell, or none
    alt No suitable shell
        TC-->>VM: Refused with a reason
    else Shell ready
        TC->>TE: run(shell, command)
        Note over TE: Holds a mutex, writes features.conf<br/>and the profile's conf
        TE->>E: Start through the shell
        Note over E: Detects hardware, runs the profile,<br/>then the features
        E-->>TE: Summary line and exit code
        TE-->>TC: EngineResult
        TC-->>VM: Written, unchanged, missing, failed
    end
```

Feature switches are filtered against what the connected backend allows before they're saved, then sent to the engine after a 350 ms debounce. Root-only commands are refused for Shizuku both in Kotlin and by the engine.

**Battery readings.** Every `BatteryReader.read()` hands the raw values to one shared `BatteryMeter` in `:domain`. It learns the phone's current unit (µA or mA) and sign, then measures drain twice: from the average current within seconds, and from the charge counter within minutes. `DrainRates.refinedBy` picks the best of those and the level history, and marks first estimates as rough. The result can't be more exact than the phone's own fuel gauge.

**Background.** `BatteryMonitorService` wakes on battery and screen broadcasts and on settings changes. Each tick runs these steps in order:

1. Read the battery and record sessions and history.
2. Check alarms and reports.
3. Update the notification and the battery widget.
4. Run `ChargingAutomation`, `ScreenOffAutomation` and `SmartSwitching`.

With app rules, `SmartSwitching` also runs alone every four seconds while the screen is on, to look at the app on screen.

While the monitor is off, `BatterySampleWorker` writes down the level every 15 minutes, for the chart of the last 24 hours only: no notification, alarms or sessions.

**Detected apps.** With `AutoProfileSettings.detect`, an app without a rule gets a mode from how hard it makes the phone work. `AppMeter` measures it with `LiveSource` while it is on screen, one sample every five seconds, and stops after one to five minutes. Load counts together with the clock, as a share of what the phone can do, so the result doesn't depend on the mode that runs. `measure/src/detect.rs` then decides two things:

- *How hard the app works* is measured, against fixed limits. Hard work leads to Performance, never to Gaming, which stops the phone's own heat limits.
- *What kind of app it is* comes from the category the app declares. For apps that declare none, a Gaussian naive Bayes model with four values (GPU, CPU, frame rate and how steady it is) guesses it, or says nothing when it isn't sure. A light video app leads to Battery.

The model starts from hand-written estimates, not from training data, and learns on the phone from apps that declare their kind. Its own guesses teach it nothing. Results stay in the `detection` store for 30 days; until then a known app costs no measuring. Anything the user set wins over a detected mode.

**Sleeping apps.** `SleepAutomation` runs on the monitor's screen changes. When the screen turns off, the engine's `drain` command reads Android's battery counters for each app; when it turns on after 20 minutes or more, it reads them again. `measure/src/sleep.rs` takes the difference, drops it if Android reset the counters in between, and compares a day of use with how often the app is opened. `AppHabits` names the apps that the phone needs awake. Sleep is a standby bucket that Android treats as forced by the user, so only using the app ends it; a seen notification counts as use, so the sleep is repeated when the screen turns off, at most every 30 minutes. Everything is kept in the `sleep` store.

If the automation steps fail, they pause for a minute; the monitor itself goes on. Automatic applies profiles without confirming them, so the profile you picked stays the one restored at boot.

**Live values.** While the overlay or live widgets are on and the screen is on, `LiveService` collects `LiveSource`, which keeps one engine process running: `watch` prints a line of values per interval. It runs through root or Shizuku, or as the app itself, and then leaves out what Android hides from apps. FPS comes from the counters SurfaceFlinger keeps per app; the engine skips the window called `TweakerOverlay`, so the overlay doesn't count itself. `LiveBoard` lays out the values and draws them for the overlay, the widgets (as pictures) and the preview in the app. It shows fewer values in a small place instead of tiny ones, and a single ring where nothing else fits. `WidgetPainter` draws a picture for each size and, from Android 12, for light and dark, and keeps them under the memory limit for widgets. Each widget keeps a look of its own in `LiveSettings.widgets`, by the number Android gave it; `LivePreset` holds the ready-made ones.

**Widget buttons.** A look with `actions` shows buttons instead of values. `ButtonBoard` draws them into the same single picture, and `WidgetPainter` lays an invisible place to tap over each. A tap starts `WidgetActionService`, because a receiver has only ten seconds, and `WidgetButtons` hands the command to `TuningController`, as the app does. `WidgetButtons.follow` runs as long as the process and draws the buttons again when the mode, the running command or the overlay changes, wherever that came from. After a refused tap, the next one within ten seconds opens the app.

**Boot.** `BootReceiver` restarts the monitor and the overlay and hands the profile to `TweakApplyService`. A flag guards against a profile that crashes the phone: it is saved before the apply and cleared only after it worked.

```mermaid
flowchart TD
    boot["BOOT_COMPLETED"] --> monitor["Start the monitor, if enabled"]
    monitor --> allowed("canReapply?")
    allowed -->|no| stop["Leave the phone alone"]
    allowed -->|yes| flag["TweakApplyService:<br/>get root, set bootApplyPending"]
    flag --> apply["Apply the profile"]
    apply -->|worked| clear["Clear bootApplyPending"]
    apply -->|failed or phone restarted| paused["Flag stays: automatic tuning is paused<br/>until the user applies a profile"]
```

Start scripts run after that, behind a flag of their own (`startPending`): it is saved before they run and cleared 20 seconds after. If it is still set at the next start, they stay off until the user turns them on.

**Temporary changes.** Android can end the app's process while a change stays on the phone. Anything the app has to undo later is therefore written to `DeviceLedger` *before* the change, and removed only after the undo worked. Don't keep such state in a field.

## The engine

```text
engine/src/
├── main.rs        commands and exit codes
├── engine.rs      safe writes, group gates, log, record of the original values
├── device.rs      CPU clusters, GPU and their frequency steps
├── profile.rs     applies a mode: which scripts run, and what Gaming holds
├── script.rs      the built-in scripts, their helpers, and running one
│   ├── session.rs     answers the helpers, passes output on, ends it in time
│   ├── undo.rs        what a user's script changed, and putting it back
│   └── check.rs       mistakes and risks, found before it runs
├── priority.rs    process priorities
├── charging.rs    charging holds
├── actions.rs     the feature switches that go with every profile
│   ├── power.rs       doze, battery and data saver, heat limits
│   ├── display.rs     touch, resolution, refresh rate
│   ├── network.rs     Wi-Fi and Bluetooth scanning, Wi-Fi sleep
│   ├── memory.rs      what happens when memory runs low
│   ├── apps.rs        game modes, removing and restoring apps
│   ├── cleanup.rs     debug output, cleaning
│   └── settings.rs    changes an Android setting and puts the old value back
├── watch.rs       live values for the overlay and the widgets
│   └── frames.rs      frames per second
├── tools.rs       Android's own commands and system properties
├── conf.rs        reads the app's KEY=value files
└── tests.rs       a folder that stands in for a phone; the tests are in tests/, by subject
```

The engine is a program that runs once per command and exits; there is no daemon. Only `watch` goes on, until its reader or the app is gone. It reads and writes kernel files, priorities and properties itself, and starts another program only for what an Android service owns (`cmd`, `dumpsys`, `wm`). Commands that don't depend on each other run side by side.

Each group is a shell script in `engine/scripts/tweaks`, built into the engine and shown by the app. It lists its nodes with the values for Battery, Balanced and Performance next to each other. Gaming uses the Performance value unless the script names another one; what only Gaming changes goes through `gaming`, which puts the phone's own value back in the other profiles.

`script.rs` and `script/session.rs` start Android's own shell for a script. Helpers such as `write` are shell functions that send their words through a pipe and read the answer from another, so no line needs a new process, and all scripts share the counters and the record of original values. A file in `custom/scripts` replaces the built-in script of the same name, and `custom/bin` comes first in `PATH`. [SCRIPTS.md](SCRIPTS.md) describes the helpers.

What needs saved state to be undone safely is still Rust: charging holds, feature switches and the release of Gaming.

In the app, `ScriptLibrary` owns the files, `ScriptRunner` runs one script at a time in a shell session of its own, and `ScriptSettings` holds when each one runs and the hash of the text that the user agreed to.

`Engine::write` is the one way to change a node:

```mermaid
flowchart TD
    start["write(node, value)"] --> exists("Node exists?")
    exists -->|no| missing["Count as missing"]
    exists -->|yes| same("Already this value?")
    same -->|yes| unchanged["Count as unchanged"]
    same -->|no| readonly("Read-only?")
    readonly -->|yes| missing
    readonly -->|no| save("First value of<br/>this boot saved?")
    save -->|no| failed["Count as failed"]
    save -->|yes| write("Write worked, and CPU<br/>limits read back the same?")
    write -->|"kernel doesn't accept it"| missing
    write -->|no| failed
    write -->|yes| written["Count as written"]
```

What each group does is in [TWEAKS.md](TWEAKS.md).

`engine/build.sh` builds it for every ABI with all that its phones must support, and Gradle packages it as `libtweaker.so`. `make release` makes one APK for all ABIs and one for each, and checks that they hold the same app; `make publish` uploads them. All have the same `versionCode`, so a phone can switch between them. Only the universal one may be named `androidtweaker-…`: older copies of the app take any APK with that name. Android only unpacks files that are named like a library, and only to a folder where root and the ADB shell can run them. Configuration, log and records stay in app-private storage; for Shizuku, which can't read those, the configuration is copied to a temporary folder.

## Measuring

```text
measure/src/
├── meter.rs       units, signs, drain and capacity from raw battery values
├── nodes.rs       first lines of many kernel files in one call
├── battery.rs     drain, time left, health, charge quality, screen time
├── monitor.rs     charge sessions, alarms, reports, when to read again
├── automatic.rs   which profile Automatic picks
├── detect.rs      what kind of app is on screen, and how hard it works
├── sleep.rs       which apps drain the battery, and may sleep
├── settings.rs    what the settings allow, and their lines for the engine
├── engine.rs      how the engine is called, what it answers, what is left to undo
├── scripts.rs     names, headers and reviews of the user's scripts
├── device.rs      CPU, GPU, memory and heat from kernel files
├── history.rs     battery history as backup and CSV
├── logs.rs        which logs there are, and how serious a line is
├── updates.rs     versions, and the release to offer
├── pattern.rs     the numbers behind the flowers
├── units.rs       battery values in the same units on every phone
├── live.rs        the engine's live lines as values, units and levels
├── ask.rs         answers questions from Kotlin by name, in JSON
└── jni.rs         the border to `Native` in :domain
```

`measure` is a library instead of a program because it keeps what it learned about the phone between two readings, and starting a process takes far longer than a reading. Android's own battery values only exist in Java, so `BatteryReader` still fetches them and hands them over.

Logic belongs in Rust and the frontend in Kotlin. Each call crosses the border once. The meter and the file reader, which run all the time, exchange plain numbers and bytes; everything else goes through `asked("name")`, which sends a `@Serializable` object as JSON and gets one back. To move more logic, add a function to `ask.rs` and keep a Kotlin function of the same name in front of it, so that its tests in `:domain` go on. A panic becomes a Java exception, so this crate must not be built with `panic = "abort"` like the engine.

The tests in `:domain` build the library for the computer they run on.

## Compatibility rules

3.x upgrades 2.x installs in place, so these must not change without a migration:

- Application ID `com.c0d3h01.androidtweaker` and the signing certificate.
- Component names (`MainActivity`, which is an alias of `AppActivity` since the app icons, the `icon.*` aliases, `BootReceiver`, `BatteryMonitorService`, `TweakApplyService`, `BatteryTileService`, `BatteryWidgetProvider`, `OverlayTileService`, `LiveWidgetProvider`, `ModesWidgetProvider`, `BoostWidgetProvider`), the `extra.SCREEN` deep link and the monitor and boot intent actions.
- Notification IDs and channel IDs.
- Engine files: `tweaks.log`, `custom/features.conf`, `custom/<profile>.conf`, `custom/scripts/`, `custom/bin/`, the charging and refresh-rate restore files, and the names in the conf files. Conf files are rewritten before every command, so their text can change together with the engine.
- CSV export and JSON backup formats.

2.x preferences and JSON history are migrated once into DataStore and Room by mappers in `:domain`, covered by `LegacyMigrationTest` and `BatteryCodecTest`.

Coding rules that follow from this design are in [CONTRIBUTING.md](../CONTRIBUTING.md#making-a-change).
