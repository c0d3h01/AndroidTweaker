# Feature guide

Four tabs: **Home**, **Tweaks**, **Battery** and **Settings**. Phones use a navigation bar; tablets and foldables get a navigation rail. The first-launch guide is always available in **Settings → Quick guide**.

<p align="center">
  <img src="screenshots/home-light.png" alt="Home in the light theme" width="220" />
  <img src="screenshots/battery.png" alt="Battery screen" width="220" />
  <img src="screenshots/live-monitor.png" alt="Live monitor" width="220" />
</p>

## Home

Everything important on one screen.

- **Battery at a glance:** level, status, time left or time to full, temperature and power. The level shape morphs when charging starts. Tap **View battery usage** for details.
- **Profiles:** one tap applies Battery, Balanced or Performance. If root isn't connected yet, the tap asks for it.
- **Quick actions:** Free RAM, Clear cache, Doze now and Reapply switches.
- **System:** CPU clock trend, memory and the hottest sensor. Tap for the live monitor, or **Device details** for hardware info.
- **Update banner:** appears when a newer stable release is out.

## Battery

Works on every phone, no root needed.

- **Live:** power draw or charging power, temperature, current and voltage, refreshed every 2 seconds. The ring becomes a moving wave while charging.
- **Charts:** level and temperature for the last 24 hours (press and drag to read values), and drain per hour with the screen on and off.
- **Health:** estimated versus design capacity, charge cycles, a confidence rating that grows with every charge, and a gentle, standard or stressful score for each charge.
- **Usage:** screen-on, awake and deep-sleep time for the past week, and apps used since the last charge (needs Usage access).
- **History:** every charge and discharge over a minute, with energy added, peak power, charger and temperatures.
- **Alerts and reports:** full, low, a target level, hot and cold. Plus a summary after each charge, overnight drops, a weekly report and unusual screen-off drain.
- **Background monitor:** a silent notification with live values and your choice of status-bar icon. It records history, raises alarms and runs charging rules.
- **Export:** sessions and samples as CSV, or a JSON backup, through the share sheet.

Also included: a 2×2 home-screen widget that follows your wallpaper, and a Quick Settings tile with live level and time left.

## Tweaks

Needs root or Shizuku. Each control shows what it needs.

<p align="center">
  <img src="screenshots/tune-features.png" alt="Tweaks: charging controls" width="220" />
  <img src="screenshots/tune-auto.png" alt="Tweaks: Smart switching rules" width="220" />
</p>

### Profiles (root)

- **Battery, Balanced and Performance**, each with 15 engine groups (CPU, GPU, scheduler, I/O, memory, thermal, doze, network, display and more) that you can turn on or off.
- **Presets:** All, Recommended (leaves thermal alone) or None.
- **Limits:** CPU and GPU ceiling as a share of each cluster's own maximum, swappiness and read-ahead.
- **Reapply on boot** restores the active profile after a restart. Turn it off and restart to skip it.
- After each apply you see how many settings changed, were already set or were refused.

Profiles work per CPU cluster. Battery caps each cluster near 70% of its maximum. Performance raises each cluster's floor without pinning it, so cores race to idle instead of heating up and throttling. Thermal limits stay unless you enable the thermal group.

### Auto (root)

Smart switching picks a profile from what the phone is doing, and returns to yours when no rule matches. Highest priority first:

| Rule | Profile | When |
| --- | --- | --- |
| Heat guard | Battery | At 40, 42 or 45 °C, until it cools 3 °C |
| Low battery | Battery | At 15, 20 or 30% unplugged, until 5 points higher |
| Battery apps | Battery | While one is on screen (needs Usage access) |
| Performance apps | Performance | While one is on screen (needs Usage access) |
| Night hours | Battery | 22:00–7:00, 23:00–7:00 or 0:00–8:00 |
| While charging | Your choice | While plugged in |

Heat acts at once. A foreground app must settle for 4 seconds; other changes wait 10 seconds, and a profile stays at least 30 seconds. Smart switching never changes the profile used at boot.

### Features

| Group | Controls | Needs |
| --- | --- | --- |
| Health & charging | Charge limit, charging bypass, temperature fuse | Root |
| Thermal | Disable throttling | Root |
| Doze & battery | Force doze on screen off, kill background apps, auto battery and data saver, doze whitelist | Shizuku or root |
| Maintenance | Free RAM and clear cache (root); clear logs, ART compilation, less debug logging, phantom-process limit | Shizuku or root |
| Bloatware | Remove apps for the main user, and restore them | Shizuku or root |
| Display | Resolution (native, 75%, 16:9), refresh-rate cap | Shizuku or root |
| Network | Keep Wi-Fi awake while charging, always-on scanning | Shizuku or root |
| Per-app modes | Game performance mode for heavy apps, battery mode for light ones | Shizuku or root |

Turning a feature off undoes it. Charging rules run in the background monitor, which turns on when you enable one; pausing the monitor releases any hold.

- **ART compilation:** choose Profile guided, Speed or Verify, optionally including system apps. Track completed, pending and failed packages in the panel and in Logs.
- **Boot recovery:** if a boot apply doesn't finish, automatic tuning pauses. Your preference stays saved, and a clean manual apply resumes it.

## Device details and live monitor

<p align="center"><img src="screenshots/device.png" alt="Device details" width="220" /></p>

- **About this device:** model, chipset, Android version and security patch, kernel, GPU, display, memory and storage.
- **Live monitor:** per-core CPU bars (clock speed relative to each core's maximum), clusters with clock history, GPU load, every thermal zone, memory and swap. Root or Shizuku unlocks sensors Android hides from apps.
- **Workload comparison:** capture two ten-sample windows, before and after a change, to compare peak CPU clocks, temperature and unplugged power draw.

CPU usage is measured from kernel time counters between samples. The header shows when the sample was taken and flags a stale reading.

## Settings

<p align="center"><img src="screenshots/appearance-glacier.png" alt="Appearance with the Glacier palette" width="220" /></p>

- **Shell access:** connect root or Shizuku and see manager, SELinux and `su` details. A granted root session reconnects on its own.
- **Updates:** check for updates, read release notes, then download, install or skip. The daily check can be turned off.
- **Appearance:** system, light or dark theme; Lime, Glacier or Ember palette; wallpaper colors (Android 12+); Solid, Frosted or Clear bars; pure black for OLED; haptics.
- **Notifications:** activity notices after confirmed actions, plus a shortcut to alerts and the monitor.
- **Tools:** Logs (engine, kernel and system, with filters, search and share) and Diagnostics (backend, engine, device and last crash, ready for a bug report).
- **Uninstall:** Android confirms before removing settings, logs and history. Exported files stay where you saved them. Reset persistent settings such as display overrides before uninstalling.
- **Support development:** GitHub Sponsors.
