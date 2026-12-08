# Compatibility contracts

3.0 rebuilds the app layer but upgrades 2.x installs in place without losing settings or history.

## Identity

- Application ID `com.c0d3h01.androidtweaker`; min SDK 26, target SDK 36, compile SDK 37.2. Signing configuration is unchanged.
- Component class names are kept: `MainActivity`, `BootReceiver`, `BatteryMonitorService`, `TweakApplyService`, `BatteryTileService`, `BatteryWidgetProvider` (now a Glance receiver, so placed widgets keep working).
- Launch extra `com.c0d3h01.androidtweaker.extra.SCREEN` with values home/battery/device/settings/performance/tweaks/hardware/logs/tools (`core/common/DeepLink`). `performance` and `hardware` open the live monitor; `tools` opens Diagnostics.
- Monitor actions `…BATTERY_MONITOR_START` / `…BATTERY_MONITOR_STOP`; boot action `…BOOT_APPLY` with extra `profile_code`.
- Notification IDs 41 (boot), 42 (activity), 43 (monitor), alarm base 500, report base 600; channels `battery_monitor`, `battery_alarms`, `battery_reports`, `activity_updates`, `boot_apply`.
- FileProvider `${applicationId}.fileprovider` and Shizuku provider `${applicationId}.shizuku`.

## Persisted data and migrations

| 2.x storage | 3.0 storage | Migration |
| --- | --- | --- |
| prefs `feature_switches` (every key) | `files/datastore/tuning.json` | `TuningSettings.fromLegacy`, keys removed after import |
| prefs `tweak_groups` (`battery.*`, `balanced.*`, `gaming.*`) | `profile_overrides.json` | `ProfileSettings.fromLegacy` per profile; Performance keeps the `gaming` prefix on read |
| prefs `profile` (`profile`, `profile_access`, `reapply_on_boot`) | `profile_selection.json` | Code 3 stays retired and never authorizes boot reapply |
| prefs `settings` (`notify_activity`) | `app_settings.json` | |
| prefs `battery` key `settings` | `battery_settings.json` | `BatteryCodec.decodeSettings` (clamped) |
| prefs `battery` keys `overnight_day`, `weekly_week` | `report_markers.json` | |
| prefs `battery` keys `samples`, `sessions` (JSON) | Room `battery_history.db` | Imported once by `BatteryHistoryRepository`, then removed |

Each migration reads only its own keys, so stores that shared a 2.x file migrate independently. Migration mappers live in `:domain` and are covered by `LegacyMigrationTest` and `BatteryCodecTest`.

## Engine

- Asset/runtime root `tweaker`, versioned `.engine-<n>` marker, `tweaks.log`, `custom/features.conf`, `custom/<profile>.conf`, `custom/charge.restore`, `custom/charge.reason` and the `__AT_EXIT:` marker are unchanged. `ENGINE_VERSION` is 13. The legacy `stock restore` command now fails before dispatching any kernel writes. 3.0.3 added the `doze now`, `doze unlist`, `apps-standard` and `phantom-reset` commands so turning a feature off undoes it (`FeatureTransitions`). 3.2.0 added `stock restore`, the `custom/stock.snapshot` file (tab-separated path and original value), the closing `summary:` line of each apply, and the `CPU_CEILING_PCT` profile override; `CPU_MAX_FREQ` is still written for older engines.
- Generated `features.conf` and profile conf text is byte-compatible with 2.x (covered by `TuningSettingsTest`, `ProfileSettingsTest`).
- Root-only commands (`apply`, `charge`, `misc`, `clean ram|cache`) are refused for Shizuku (ADB) both in Kotlin (`EngineCommand.requiresRoot`) and inside the shell.

## Exports

CSV and backup JSON (version 1, compact keys) are unchanged, including the documented CSV sample-header inconsistency.
