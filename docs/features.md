# Feature guide

AndroidTweaker has five sections. Everything outside **Tune** works without root.

<p align="center">
  <img src="screenshots/battery.png" alt="Battery screen" width="220" />
  <img src="screenshots/tune-features.png" alt="Tune features" width="220" />
  <img src="screenshots/live-monitor.png" alt="Live monitor" width="220" />
</p>

## Home

- **Battery at a glance:** level, status, time left or time to full, temperature and power.
- **Quick profile:** one tap applies Battery, Balanced or Performance. If root isn't connected yet, the tap asks for it.
- **Quick actions:** Free RAM, Clear cache, Doze now, and Reapply switches.
- **System glance:** CPU load trend, memory use and the hottest sensor. Tap it to open the live monitor.
- **Update banner:** appears when a newer stable release is available.

## Battery

- **Dial and live tiles:** power draw or charging power, temperature, current and voltage, refreshed every 2 seconds while visible.
- **Live:** battery level and temperature over the last 24 hours (press and drag a chart to read exact values), plus drain per hour with the screen on and off.
- **Health:** estimated capacity versus design capacity, charge cycles, a confidence rating that grows with every charge, and a gentle/standard/stressful quality score for each charge.
- **Usage:** screen-on, awake and deep-sleep time for the past week, and the apps used since your last charge (requires the optional Usage access grant).
- **History:** every charge and discharge longer than a minute. Expand an entry for energy added, peak power, charger and temperatures.
- **Background monitor:** a silent notification with live values and a status-bar icon style of your choice. It records history, raises alarms and runs charging and screen-off automation.
- **Alerts:** full, low (at the level you choose), a target level while charging or draining, hot and cold. Reports: a summary after each charge, an overnight drop, a weekly summary, and unusual screen-off drain.
- **Export:** a CSV of sessions and samples, or a JSON backup, through the Android share sheet.

Widget: a 2×2 battery dial that follows your wallpaper colors. Quick Settings tile: live level, time left, and a tap to pause or resume the monitor.

## Tune

Requires root or Shizuku. Each control shows what it needs.

**Profiles** (root):

- Battery, Balanced and Performance, each with 15 engine groups (CPU, GPU, scheduler, I/O, memory, thermal, doze, network, display and more) that you can switch on and off.
- Presets: All, Recommended (leaves thermal alone) or None.
- Limits: CPU and GPU ceiling, swappiness and read-ahead.
- **Reapply on boot** restores the active profile after a restart.

**Features:**

| Group | Controls | Needs |
| --- | --- | --- |
| Health & charging | Charge limit, charging bypass, temperature fuse | Root |
| Thermal | Disable throttling | Root |
| Doze & battery | Force doze on screen off, kill background apps, auto battery saver, auto data saver, doze whitelist | Shizuku or root |
| Maintenance | Free RAM and clear cache (root); clear logs, recompile ART, reduce debug logging, phantom-process limit | Shizuku or root |
| Bloatware | Pick apps to remove for the main user; restore any of them | Shizuku or root |
| Display | Resolution (native, 75%, 16:9), refresh-rate cap | Shizuku or root |
| Network | Keep Wi-Fi awake while charging, always-on scanning | Shizuku or root |
| Per-app modes | Heavy apps get game performance mode, light apps get battery mode | Shizuku or root |

Turning a feature off undoes it: the display resets, removed apps leave the whitelist or game mode, and the phantom limit is restored. Charging rules and screen-off automation run in the background monitor, which turns on when you enable one.

## Device

- **About this device:** model, chipset, Android version and security patch, kernel, GPU, display, memory and storage.
- **Live monitor:** per-core CPU bars, clusters with clock history, GPU load, every thermal zone, and memory and swap. Sensors that Android hides from apps are read through root or Shizuku when either is connected.

## Settings

- **Shell access:** connect root or Shizuku and see manager, SELinux and `su` details. A granted root session reconnects on its own.
- **Updates:** check for updates, read release notes, download, install or skip, and turn the daily check on or off.
- **Appearance:** system, light or dark theme, wallpaper colors (Android 12+), pure black for OLED, and haptics.
- **Notifications:** activity notices after confirmed actions, plus a shortcut to Alerts & monitor.
- **Tools:** Logs (engine, kernel and system, with filters, search and share) and Diagnostics (backend, engine, device and the last crash, ready to share in a bug report).
- **Support development:** GitHub Sponsors.
