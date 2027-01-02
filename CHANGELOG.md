# Changelog

All notable changes to AndroidTweaker. Versions follow [semantic versioning](https://semver.org).

## [Unreleased]

- A new look, drawn from one pattern of 100 seeds. On Home, each seed is one percent of your battery, and each mode has its own flower and color.
- Tweaks are small tiles that take the color of your mode while they are on. Tap a word, a tile or a choice on their pages to change it.
- Home and Battery show the last 24 hours without the background monitor too. The app writes down the level every 15 minutes, without a notification.
- On a new install, the background monitor starts after the quick guide, so history, health and alerts work from the first day. Turn it off under Battery.
- The time left is evened out over ten minutes, so it stays the same from page to page.
- Every page is more compact, so much less scrolling is needed. Home fits one screen: the battery beside its flower, your modes, six live readings, the last 24 hours and four shortcuts.
- The app no longer asks you to connect your phone. Tweaks lists first what works on your phone as it is, then what Shizuku or root would add. Where a tweak needs root, an alert that works on every phone is offered instead.
- Every feature stays visible on every phone, with or without root or Shizuku. What your phone can't use yet is faded and says what it needs: root, Shizuku or a newer Android. Tap it to set that up.
- Automatic can find the mode for apps without a rule. It measures how hard each app works your phone while you use it: demanding apps get Performance, light video apps get Battery, and all others keep your mode. App rules shows what it found, and a rule of yours always wins. Needs root; turn it on under Tweaks → Automatic.
- Standby can put apps that drain the battery to sleep for you. While the screen is off, the app measures what each app uses; the ones you open often may use more. Forgotten apps are offered for deep sleep, which starts only when you tap it. Sleeping apps lists every app with the reason and wakes them again. Keyboards, calls, alarms and the apps you keep awake never sleep. Needs Shizuku or root.
- Automatic can make the battery last until a time you choose: when it won't, it uses Battery until you plug in or that time comes.
- Clean up can close background apps.
- Smart switching is now called Automatic, and Maintenance is called Clean up. The detailed settings of a mode are under Tweaks → Advanced.
- Every tweak is now a plain shell script. Tweaks → Scripts shows them all: read and edit them, restore the original, write your own or import a file. Your scripts run by hand with live output, with a mode, or when the phone starts, and the app can undo what it saw them change.
- Scripts can use your own programs: import one built for Android and call it by its name.
- Live overlay: FPS, CPU, GPU, temperatures, memory, power and network above any app. Pick one of ten styles, the readings, size, color and background, drag it where you want it and lock it so that touches go through. A Quick Settings tile shows and hides it.
- A new home screen widget shows the same live values, and the battery widget is now a flower with a seed for each percent. Find both under Tweaks → Live values.
- Widgets with buttons: Modes switches the mode with one tap, RAM boost frees memory and says how much, and Control panel has both and more: close background apps, clear the cache and show the overlay. You choose which buttons a widget has. The mode that runs is lit, also when you changed it in the app.
- Twelve finished widget designs in four groups: everything at a glance, buttons, battery, and speed and heat. Pick one, change its style, colors and content next to a live preview, and add it to the home screen. Each widget keeps its own look: tap it in the app or hold it on the home screen to change it.
- Widgets fit every size. A small one shows fewer values or buttons, never tiny ones, and they follow the light and dark theme.
- Downloads for one processor type are about 40% smaller than the one for every phone. Updates pick the right one by themselves.
- App modes shows what each app got, and why when Android says no: the game has no such mode, Android doesn't count the app as a game, or it isn't installed. Before, every refusal read "doesn't support". The log has Android's own words.
- Games without a performance mode can run with a lower resolution for more speed, on Android 14 and newer. If the phone ignores it, the app says so.
- Settings → App icon has six new icons in a gaming style: Neon, Reactor, Target, Pixel, Inferno and Stealth.
- Settings → Your pattern grows a pattern of your own from a number.
- Pages open as a flower from the spot you touch and close into it, with the app's back button and with Android's. Animations stop when Android's Remove animations is on.
- Settings → Animations turns them all off, for a smoother app on slower phones. Phones that Android marks as low on memory start with them off.

## [3.6.0] — 2026-12-28

Includes the fixes of 3.5.2, which had no release of its own.

- New Gaming profile: holds the CPU, GPU, memory bus and storage at full speed and stops the vendor's heat limits, even when the phone gets hot. Applying another profile releases it.
- A switch under Features → Heat can lock MediaTek GPUs at full speed while Gaming runs. It is off by default, because some phones then ignore heat and battery limits.
- Trim storage under Features → Maintenance tells the storage which space is free, which can keep it fast.
- Each profile can have its own CPU governor, from the ones your phone offers. Default goes back to the phone's own.
- Maintenance → When memory runs low: keep more apps open, or free memory sooner for games. Works on Android 12L and newer with Shizuku or root, on phones that support it.
- The live battery notification shows time left, power and temperature while closed; newer Android versions hid them behind its progress bar. Open it for more: current, voltage, charge in the battery, cycles, drain with the screen on and off, and what happened since the monitor started or the charger changed. Values your phone hides are left out.
- App modes tells you when an app doesn't support a game mode. Before, it said the mode was set.
- Usage access works on phones that grey out its switch as a restricted setting. With root or Shizuku connected, Grant turns it on directly. Without them, Battery → Usage explains how to unlock it and opens the right page.
- Every screen is more compact and uses the same rows. Values open in a list from the bottom instead of rows of chips.
- Features are grouped into eight pages, and the list shows what is on in each.
- Heat settings are together on one page: throttling, the GPU lock, live temperatures, the heat guard and the temperature fuse.
- The Auto tab is now called Smart switching and reads as a list of rules in the order they are checked.
- Reapply switches moved from Home to Tweaks → Features → Maintenance, and Device details to Settings. Wallpaper colors are the first entry under Settings → Palette.
- Applying a profile takes a fraction of a second instead of several. The engine that changes the settings is now a small program written in Rust instead of shell scripts.
- Battery limits the GPU to about 70% of its speed, as described. Before, it held the GPU at its lowest speed, and Performance never raised the GPU's lowest speed.
- Disk and network settings that were applied are no longer reported as failed. These wrong reports could also pause automatic tuning after a restart.
- Applying a profile keeps recently used apps and files in memory. Maintenance → Free RAM still clears them.
- App rules replace the lists of Performance and Battery apps. Each app can have its own profile, refresh rate and CPU limit while it is on screen. Your existing lists become rules.
- Watching which app is on screen no longer repeats the whole battery check every four seconds.
- Screen-on and screen-off drain count only their own time, and charging no longer distorts them. The time left, the overnight report and the drain alert are more accurate as a result.
- "Apps since last charge" counts the time since the charge ended. Before, it could include the whole day.
- The battery monitor starts again by itself after an app update.
- At 100% on the charger, Home and Battery say "Fully charged" instead of measuring forever.
- A profile shows "Edited" when you changed it without applying it, and "Restarted" when a restart of the phone cleared it. Before, both still showed "Active".
- Live CPU, GPU and temperature readings through root or Shizuku use one command without extra processes, and no longer wait for a tweak that is running.
- Always-on scanning, Keep Wi-Fi awake and Disable throttling leave the phone alone while they are off. Before, every apply overwrote Android's own Wi-Fi and Bluetooth settings and turned on thermal zones that the vendor leaves off.
- Turning off Disable throttling, Reduce debug logging, Always-on scanning or Keep Wi-Fi awake undoes the change, also when it has to wait for root. Scanning and Wi-Fi go back to the values you had before.
- Keep Wi-Fi awake applies while charging, as described, and not all the time.
- Going back to the default resolution keeps your Android display size.
- Charge limits, the temperature fuse and battery alarms keep working while apps are being recompiled, and recompiling can be cancelled.
- Features shows when charging is held, waits for root or has no control the app can use. The app no longer asks the engine every 20 seconds while the battery is far from a limit.
- Removing apps no longer fails because one of them is already gone, and a restored app leaves the list.
- Clear logs no longer shrinks Android's log buffers.
- The tweak log stays under 512 KB. A run without failures isn't marked as an error, and system log lines use Android's own rating.
- An available update is still offered after a restart of the app. Checking by hand shows a version you skipped, a failed background check stays quiet, and the install goes on by itself once you allow it.
- Scrolling takes less work: the top bar and title are no longer rebuilt for every scrolled pixel, and the blurred bars cost less to draw.
- Home no longer keeps redrawing when the phone is fully charged on the charger, and status dots pulse three times instead of endlessly.
- The app opens a little faster, because Android can prepare more of its code ahead of time.
- Home shows the battery level right away instead of after the hardware readings, and the Battery tab does its calculations in the background.
- Reapply on boot and Smart switching no longer stop for good when the phone refuses a single setting. If they are paused now, apply a profile once.
- Clear cache no longer deletes your own files in /data/local/tmp.
- An update whose checksum is missing or unreadable is refused.
- Balanced and Performance restore the GPU speed on more phones.
- Profiles no longer replace or delete idle timings that you set yourself.
- Per-app modes are hidden before Android 12, which doesn't have them.
- Only launchers get a launcher's priority, not every app with "home" in its name.
- The uninstall dialog says what to do while charging is held.
- Profiles keep the CPU governor that came with your phone or kernel, such as `walt` or `sched_pixel`. Before, they replaced it with a generic one.
- GPU limits can also reach MediaTek, Google Tensor and Samsung Exynos phones. Before, only Adreno GPUs and a few older ones were found.
- Balanced and Performance give the fastest cores their full speed on phones that list their boost speeds separately.
- Performance reacts faster on newer kernels, which used the same long delay for speeding up as for slowing down.
- CPU boost works on newer kernels, which replaced the control that it used.
- Visible apps keep their full share of the CPU, and only background apps give way. Before, every profile put visible apps behind some system work.
- Network buffers are never made smaller than your phone's own, and storage requests are merged again, which helps phones with eMMC storage or an SD card.
- A setting that your kernel doesn't accept counts as not supported instead of failed.
- The charge limit, bypass and temperature fuse can use the charging controls of more phones, from Google, Xiaomi, OnePlus, Oppo, Huawei, LG, Asus and Nubia, and of phones with MediaTek chips.
- Double-tap to wake is a switch under Features → Display. Before, every profile turned it on.
- Performance no longer moves all work to the big cores, keeps more files in memory and starts the app on screen on idle cores first.

## [3.5.2] — 2026-12-26

- The charge limit, bypass and temperature cut-off hold again after a restart of the phone. Before, a restart during a hold let the battery charge past the limit.
- Battery Saver and Data Saver that were turned on for screen-off are turned off again even if Android closed the app in the meantime. If either was already on, it stays on.
- Smart switching puts your own profile back after Android closed the app, and once root is available again.
- Undoing a feature switch is tried again if it failed or the app closed too early.
- Turning the battery monitor off and quickly on again leaves it on.
- Logs always show the source you selected, and an unanswered install dialog no longer blocks updates.
- Applying a profile again no longer pushes process priorities further each time. Priorities that Android set higher stay, and every matching process is covered.

## [3.5.1] — 2026-12-22

- Profile names on the Tweaks tab stay on one line. The three profile cards stack when a name doesn't fit beside the others, including with large text.
- The Apply button on the Tweaks tab sits above the navigation bar at full width instead of covering the settings behind it.

## [3.5.0] — 2026-12-21

- Redesigned the app with Material 3 Expressive: spring motion that respects Remove animations, emphasized type for titles and key numbers, Material shapes for icons, segmented lists and connected button groups.
- New navigation bar with pill indicators on phones and a navigation rail on tablets that expands from 840 dp. Screens open with a large title that hands over to the pinned bar as you scroll.
- Home shows the battery level in a shape that morphs when charging starts, the Battery tab's ring turns into a moving wave while charging, and the Tweaks profile cards morph their icons when selected.
- Brand palettes follow Android 14's contrast setting.
- Removed the beta update channel and its switch in Settings → Updates. Every install now follows stable releases, and anyone on a beta build moves to this release.

## [3.4.3] — 2026-12-08

- Disabled live stock restore and kept the existing Reapply on boot switch for controlling profile application after restart.

## [3.4.2] — 2026-12-08

- Promotes the beta-tested four-tab glass navigation, quick guide and live monitoring to the stable channel.

## [3.4.2-beta.1] — 2026-12-08

- Opens the beta update channel for the 3.4.1 feature set, including glass navigation, guided tuning controls and live monitoring.

## [3.4.1] — 2026-12-07

- Aligned the fixed header with the content and made the active dock tab translucent.
- Removed the engine’s dependency on `awk` for display resolution and GPU detection on Android 8.

## [3.4.0] — 2026-12-07

- Added a skippable guide, contextual help and an uninstall action. Automatic backup and device transfer exclude private app data.
- Added timestamped CPU usage readings from kernel counters and corrected battery temperature, GPU percentage and history chart calculations.

## [3.3.2] — 2026-12-07

- Grouped navigation into four tabs with direct access to performance tweaks and battery usage. New installs default to Clear glass.

## [3.3.1] — 2026-12-07

### Added
- Pinned glass headers and a floating phone navigation dock, with solid, frosted, and clear bar styles.
- Glacier and Ember palettes alongside the original Lime palette. Appearance changes preview live.

## [3.3.0] — 2026-12-07

### Added
- Opt in to beta releases in Settings → Updates. Beta users can also install newer stable releases without reinstalling AndroidTweaker.

## [3.2.2] — 2026-12-07

### Added
- The splash screen sweeps the speedometer needle on Android 12 and newer, then fades into the app. Android 8–11 uses the same fade with the static mark.

## [3.2.1] — 2026-12-07

### Changed
- Redesigned the launcher and splash screen with a lime speedometer mark. The launcher icon supports Android's themed icons.

## [3.2.0] — 2026-12-03

### Added
- **Smart switching** (Tune → Auto, root): picks Battery when the phone is hot or low, Performance or Battery while chosen apps are on screen, Battery overnight and a chosen profile while charging, then returns to your own profile. Heat and app rules act at once; other changes settle for 10 seconds and a profile is kept at least 30 seconds, so a glance at another app costs nothing.
- **Restore stock values**: the engine records each kernel value before it first changes it, and one tap writes them all back without a reboot.
- **Measured results**: after an apply, the app says how many settings changed, were already set or were refused by the kernel.

### Changed
- Profiles are cluster-aware (engine 10). CPU and GPU targets are worked out from each cluster's own frequency table and snapped to real steps, instead of one value from the fastest core written to every cluster.
  - Battery caps each cluster near 70% of its own maximum, where energy per instruction starts climbing steeply.
  - Performance raises the floor to 30% of each cluster's range and never pins minimum to maximum, so cores finish sooner and sleep sooner instead of heating up and throttling.
  - The Performance GPU keeps napping and keeps its thermal limits.
  - Input boost asks each cluster for its own step. The CPU and GPU ceiling limits apply per cluster.

### Fixed
- Frequency writes are ordered so the kernel never rejects a minimum above the current maximum.
- An empty value is never written to a kernel node.

## [3.1.0] — 2026-12-02

### Added
- In-app updates from GitHub: a daily check plus a manual one, release notes, a download with progress, SHA-256 and same-signer verification, and installation through Android's package installer. Releases can be skipped, and automatic checks turned off.
- Release pipeline: when a new version reaches `main`, GitHub Actions tests, builds, signs, tags and publishes the APK with a checksum and these notes.
- Sponsor on GitHub entry in Settings.
- The last crash is kept on the device and shown in Diagnostics.
- Backup and device-transfer rules covering settings and battery history only.

### Changed
- Layout pass across every screen: wrapping choice chips, equal-height adaptive tiles (1, 2 or 4 columns), profile cards that stack on narrow phones, and a dial sized to the screen. Tablets and foldables get a navigation rail, and landscape notches are respected.
- Sentence-case section headings marked for screen readers. Numbers use Inter tabular figures.

## 3.0.3 (unreleased build)

### Fixed
- Turning a feature off now undoes it: resolution and refresh-rate reset, the phantom limit is restored, removed apps leave the doze whitelist and game mode, and forced doze is released (engine 9).
- "Doze now" enters idle immediately.
- Enabling a charging rule or screen-off automation starts the monitor that enforces it.
- The app picker lists system apps through the shell on Android 11+.
- Notification permission is requested when enabling the monitor or activity notices.
- Long engine commands no longer end the root session. A granted root session reconnects automatically. Shizuku state is tracked live.

## 3.0.1 (unreleased build)

### Fixed
- Root is requested on demand and remembered across launches. The first `su` prompt gets more time. Denials show the reason.
- Android lint errors that failed CI.

## 3.0.0 (unreleased build)

### Changed
- Complete rebuild of the app layer:
  - a pure `:domain` module;
  - Hilt, typed DataStore and Room, with lossless migration from 2.x;
  - an adaptive Material 3 interface with spring motion;
  - a Glance widget.

[3.5.0]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.5.0
[3.4.3]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.4.3
[3.4.2]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.4.2
[3.4.2-beta.1]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.4.2-beta.1
[3.2.0]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.2.0
[3.1.0]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.1.0
