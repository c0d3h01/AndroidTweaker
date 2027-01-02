# Privacy policy

_Last updated: 2 January 2027 · applies to AndroidTweaker 3.1 and later_

AndroidTweaker is an open-source app that runs entirely on your device. It has no accounts, analytics, advertising, crash reporting service or third-party SDKs that collect data.

## Data the app keeps on your device

| Data | Why | Where |
| --- | --- | --- |
| Battery samples (24 hours) and charge/discharge sessions | Charts, health, history, reports. The level is recorded every 15 minutes, also while the background monitor is off | App storage (`battery_history.db`) |
| Your settings and tuning choices | Restore your configuration | App storage (`files/datastore/`) |
| Which apps were measured and how hard they worked the phone (only with "what fits them" on under Automatic) | Picking a mode for each app; counts for 30 days | App storage (`files/datastore/detection.json`) |
| Which apps sleep, and what each app used in the background in the last 24 hours (only when you use sleeping apps under Standby) | Finding apps that drain the battery | App storage (`files/datastore/sleep.json`) |
| Engine log and the last crash report | Troubleshooting, shown in Logs and Diagnostics | App storage |
| App usage time (only with the optional Usage access grant) | "Apps since last charge"; how often you open an app, for Standby | Read live from Android; not stored |

You can delete battery history from Battery → History, or clear all app data from Android's app settings. Settings → Uninstall AndroidTweaker opens Android’s removal prompt. Removing the app deletes its private data. Settings and history are excluded from automatic backup and device transfer. Files you exported separately stay where you saved them.

## Network

The only network traffic is the **update check**:

- `GET https://api.github.com/repos/c0d3h01/AndroidTweaker/releases`, once a day and when you tap Check for updates;
- a download of the release APK from GitHub when you choose to update.

These requests carry no identifiers beyond what any HTTPS request does (your IP address and a generic `AndroidTweaker-Updater` user agent). GitHub's [privacy statement](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement) applies to those requests. You can turn off automatic checks in Settings → Updates.

## Sharing

Exports, logs and diagnostics leave your device only when you share them through the Android share sheet, to the app you choose.

## Permissions

| Permission | Used for |
| --- | --- |
| Notifications | Monitor notification, alarms, reports, update notice |
| Foreground service, boot completed | Background monitor; live overlay and widgets; profile reapply after reboot |
| Show over other apps (optional; asked when you turn on the overlay) | The overlay with live values |
| Usage access (optional; you grant it in Android's settings, or with Grant through root or Shizuku) | Per-app screen time; the app on screen for Automatic; how often an app is opened for Standby |
| Internet, network state | Update check and download |
| Install packages | Installing an update you confirmed |
| Request package removal | Opening Android's uninstall prompt for AndroidTweaker |
| Shizuku (optional) | Running tuning commands without root |

## Contact

Questions: open a [discussion](https://github.com/c0d3h01/AndroidTweaker/discussions). Security issues: see [SECURITY.md](SECURITY.md).
