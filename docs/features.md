# Feature guide

Use **Home**, **Tweaks**, **Battery** and **Settings** in the glass navigation bar on phones or the navigation rail on tablets and foldables. The first-launch guide introduces the screens. Open **Settings → Quick guide** to revisit it.

<p align="center">
  <img src="screenshots/battery.png" alt="Battery screen" width="220" />
  <img src="screenshots/tune-features.png" alt="Tweaks features" width="220" />
  <img src="screenshots/live-monitor.png" alt="Live monitor" width="220" />
</p>

## Home

- **Battery at a glance:** level, status, time left or time to full, temperature and power. Tap **View battery usage** to open the Usage tab.
- **Quick profile:** one tap applies Battery, Balanced or Performance. If root isn't connected yet, the tap asks for it.
- **Quick actions:** Free RAM, Clear cache, Doze now, and Reapply switches.
- **System glance:** Relative CPU clock speed trend, memory use and the hottest sensor. Tap it to open the live monitor.
- **Update banner:** appears when a newer release is available on your update channel.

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

## Tweaks

Requires root or Shizuku. Each control shows what it needs.

**Profiles** (root):

- Battery, Balanced and Performance, each with 15 engine groups (CPU, GPU, scheduler, I/O, memory, thermal, doze, network, display and more) that you can switch on and off.
- Presets: All, Recommended (leaves thermal alone) or None.
- Limits: CPU and GPU ceiling (a percentage of each cluster's own maximum), swappiness and read-ahead.
- **Reapply on boot** restores the active profile after a restart.
- To skip profile reapply, turn off **Reapply on boot** and restart. Reset persistent settings such as display overrides separately.
- After an apply, the app reports how many settings changed, were already set or were refused.

Profiles work per CPU cluster: Battery caps each cluster near 70% of its own maximum, and Performance raises each cluster's floor without pinning it at maximum, so cores race to idle instead of heating up and throttling. Thermal limits stay in place unless you enable the thermal group.

<p align="center"><img src="screenshots/tune-auto.png" alt="Tweaks Auto: Smart switching rules" width="220" /></p>

**Auto** (root): Smart switching changes profile from what the phone is doing and returns to yours when no rule matches. Rules, highest priority first:

| Rule | Profile | Detail |
| --- | --- | --- |
| Heat guard | Battery | At 40, 42 or 45 °C battery temperature, until it cools 3 °C |
| Low battery | Battery | At 15, 20 or 30% while unplugged, until 5 points higher |
| Battery apps | Battery | While one is on screen (needs Usage access) |
| Performance apps | Performance | While one is on screen (needs Usage access) |
| Night hours | Battery | 22:00–7:00, 23:00–7:00 or 0:00–8:00 |
| While charging | Your choice | While plugged in |

Heat acts immediately. A matching foreground app must settle for four seconds. Other changes wait 10 seconds and a profile is kept at least 30 seconds. Smart switching runs in the battery monitor and never changes the profile used for boot reapply.

**Features:**

| Group | Controls | Needs |
| --- | --- | --- |
| Health & charging | Charge limit, charging bypass, temperature fuse | Root |
| Thermal | Disable throttling | Root |
| Doze & battery | Force doze on screen off, kill background apps, auto battery saver, auto data saver, doze whitelist | Shizuku or root |
| Maintenance | Free RAM and clear cache (root); clear logs, ART compilation, reduce debug logging, phantom-process limit | Shizuku or root |
| Bloatware | Pick apps to remove for the main user; restore any of them | Shizuku or root |
| Display | Resolution (native, 75%, 16:9), refresh-rate cap | Shizuku or root |
| Network | Keep Wi-Fi awake while charging, always-on scanning | Shizuku or root |
| Per-app modes | Heavy apps get game performance mode, light apps get battery mode | Shizuku or root |

Turning a feature off undoes it: the display resets, removed apps leave the whitelist or game mode, and the phantom limit is restored. Charging rules and screen-off automation run in the background monitor, which turns on when you enable one.

**ART compilation:** Choose Profile guided, Speed, or Verify, and optionally include system packages. The panel tracks completed requests, pending packages and failures. Per-package output is available in the panel and in Logs.

**Boot recovery:** An incomplete boot apply pauses automatic tuning. The preference stays saved. A clean manual apply clears the pause.

## Device details and live monitor

From Home, tap **Device details** in the System section for hardware information, or tap the System card for live readings. CPU usage comes from changes in kernel time counters between samples. The per-core bars show clock speed relative to the maximum. The header timestamps the sample and identifies a stale reading when sampling stalls.

- **About this device:** model, chipset, Android version and security patch, kernel, GPU, display, memory and storage.
- **Workload comparison:** Capture two separate ten-sample windows for peak CPU clocks, battery temperature, and unplugged power draw. Use the same workload and conditions for both captures.
- **Live monitor:** per-core CPU bars, clusters with clock history, GPU load, every thermal zone, and memory and swap. Sensors that Android hides from apps are read through root or Shizuku when either is connected.

## Settings

![Glacier palette in the Appearance controls](screenshots/appearance-glacier.png)

- **Shell access:** connect root or Shizuku and see manager, SELinux and `su` details. A granted root session reconnects on its own.
- **Updates:** check for updates, read release notes, download, install or skip, and turn the daily check on or off.
- **Appearance:** Clear glass is the default. Choose Solid, Frosted or Clear bars and preview the Lime, Glacier or Ember palette. Other options include the system, light or dark theme, wallpaper colors (Android 12+), pure black for OLED, and haptics.
- **Notifications:** activity notices after confirmed actions, plus a shortcut to Alerts & monitor.
- **Tools:** Logs (engine, kernel and system, with filters, search and share) and Diagnostics (backend, engine, device and the last crash, ready to share in a bug report).
- **Uninstall AndroidTweaker:** Android asks for confirmation before removing private settings, logs, updates and history. Separately exported files stay in their chosen location. Reset persistent settings such as display overrides separately before uninstalling.
- **Support development:** GitHub Sponsors.
