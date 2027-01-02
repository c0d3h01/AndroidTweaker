<div align="center">

<h1><img src="docs/screenshots/banner.png" alt="AndroidTweaker. Know your battery. Tune your phone." width="100%" /></h1>

Live battery stats, health and smart alerts for Android, plus performance profiles, charge limits and thermal control with root.

[![Release](https://img.shields.io/github/v/release/c0d3h01/AndroidTweaker?sort=semver&display_name=tag&label=release&color=2ea44f)](https://github.com/c0d3h01/AndroidTweaker/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/c0d3h01/AndroidTweaker/total?color=f77f00)](https://github.com/c0d3h01/AndroidTweaker/releases)
[![License: MIT](https://img.shields.io/badge/license-MIT-8250df)](LICENSE)
[![Telegram channel](https://img.shields.io/badge/telegram-channel-26a5e4?logo=telegram&logoColor=white)](https://t.me/c0d3h01prjkts)
[![Sponsor](https://img.shields.io/badge/sponsor-GitHub-e5343d?logo=githubsponsors&logoColor=white)](https://github.com/sponsors/c0d3h01)

[**Download**](https://github.com/c0d3h01/AndroidTweaker/releases/latest) · [How it works](#how-it-works) · [Tweaks explained](docs/TWEAKS.md) · [Changelog](CHANGELOG.md)

Android 8.0+ · phones, tablets and foldables · open source, no ads, no tracking

</div>

## Features

- **Battery stats.** Live power and temperature, a health estimate, and history you can export. The notification keeps the main readings in view.
- **Live overlay and widgets.** FPS, CPU, GPU, temperatures, memory, power and network above any app or game and on your home screen, in ten styles that you can size, color and fill as you like. Widgets with buttons switch the mode, free up memory and more with one tap.
- **Alerts.** Alarms for full, low, a target level, hot and cold, plus charge and weekly reports.
- **Profiles** (root). Battery, Balanced, Performance or Gaming, fitted to your phone's CPU and reapplied after a restart. Adjust each one: CPU governor, CPU and GPU limits, swappiness and more.
- **Charging care** (root). Charge limit, charging bypass and a temperature fuse.
- **Automatic** (root). Changes the profile by app, battery level, temperature, time or charging, makes the battery last until a time you choose, and can find the mode that fits each app.
- **Sleeping apps** (Shizuku or root). Finds apps that drain the battery in the background and puts them to sleep. Deep sleep only when you say so.
- **More controls** (Shizuku or root). Doze, display, network, game modes, app removal, cleanup, and how early Android closes background apps.

<details>
<summary><b>More screenshots</b></summary>

<p align="center">
  <img src="docs/screenshots/tweaks.png" alt="Tweaks: a tile for each page, in color when it is on" width="200" />
  <img src="docs/screenshots/automatic.png" alt="Automatic: the rules that change the mode, as sentences" width="200" />
  <img src="docs/screenshots/charging.png" alt="Charging: the battery as a flower of 100 seeds, with a marker for the limit" width="200" />
  <img src="docs/screenshots/battery.png" alt="Battery: live level, power, temperature, current and voltage" width="200" />
  <img src="docs/screenshots/live-monitor.png" alt="Live monitor: core speeds, usage and clusters" width="200" />
</p>

</details>

## What each access level adds

| | No root | Shizuku | Root |
| --- | :---: | :---: | :---: |
| Live battery stats, health, alarms, history, widget and Quick Settings tile | ✓ | ✓ | ✓ |
| Device overview and live CPU, GPU, thermal and memory monitor | ✓ | ✓ | ✓ |
| Widget buttons for modes, RAM boost and clearing the cache | | | ✓ |
| Overlay and widgets with memory, battery, power, network and CPU speed | ✓ | ✓ | ✓ |
| FPS, GPU, CPU use and chip temperatures in the overlay and widgets, where the phone gives them | | ✓ | ✓ |
| Doze, sleeping apps, network, display, app modes, app removal, cleanup, background app limits | | ✓ | ✓ |
| Battery, Balanced, Performance and Gaming profiles, CPU governor, Automatic, reapply on boot | | | ✓ |
| Charge limit, charging bypass, temperature fuse, thermal control | | | ✓ |

[Tweaks explained](docs/TWEAKS.md) covers what each tweak changes and its trade-off. In the app, **Settings → Quick guide** walks through the screens.

## Install

1. Download the APK from the [latest release](https://github.com/c0d3h01/AndroidTweaker/releases/latest) and open it. The one named `androidtweaker-…` works on every phone; `android-tweaker-…-arm64-v8a-…` is a smaller download for almost every current one.
2. Allow your browser or file manager to install apps when Android asks.
3. Optional: connect **root** (Magisk, KernelSU, APatch) or **[Shizuku](https://shizuku.rikka.app/)** from Home, or later under **Settings → Shell access**.

The app checks for new stable releases once a day, verifies each download and asks before installing. To check a download yourself, keep the APK and its `.sha256` file together and run `sha256sum -c *.apk.sha256`.

## How it works

A Kotlin app decides *what* to change. A small Rust engine, bundled in the APK, runs the tweaks, which are [plain shell scripts](docs/SCRIPTS.md) that you can edit or add to in the app. Without root or Shizuku, the app only reads what Android reports.

```mermaid
flowchart TD
    readings["Battery and sensor readings"] -->|no access needed| app["AndroidTweaker app<br/>screens, monitor, rules"]
    app -->|root or Shizuku| engine["Rust engine<br/>runs once per command"]
    engine -->|root only| kernel["Kernel<br/>CPU, GPU, memory, charging"]
    engine -->|root or Shizuku| services["Android services<br/>doze, display, network, apps"]
```

### When you apply a profile

```mermaid
sequenceDiagram
    actor You
    participant App
    participant Engine as Rust engine
    participant Kernel
    You->>App: Tap Apply
    Note over App: Asks for root if it isn't connected
    App->>Engine: Profile, your governor and limits
    Engine->>Kernel: Detect CPU clusters and GPU
    loop Each setting in the groups you left on
        Engine->>Kernel: Read the current value
        opt Present and different
            Note over Engine: Saves the original value
            Engine->>Kernel: Write the new value
        end
    end
    Engine-->>App: Written, unchanged, missing, failed
    App-->>You: Result
```

With **Reapply on boot** on, the app does this again after a restart.

### In the background

The battery monitor wakes when something happens, such as a new battery level, a charger or the screen turning on. It uses timers only when a feature needs them.

```mermaid
flowchart LR
    event["Battery, charger<br/>or screen event"] --> monitor["Battery monitor"]
    monitor --> history["History and reports"]
    monitor --> alerts["Alarms"]
    monitor --> show["Notification and widget"]
    monitor --> charge["Charge limit, bypass,<br/>temperature fuse"]
    monitor --> smart["Automatic"]
    charge -->|root| engine["Rust engine"]
    smart -->|root| engine
```

More detail: [architecture](docs/ARCHITECTURE.md) · [Automatic rules](docs/TWEAKS.md#automatic) · [how updates are verified](SECURITY.md#how-updates-are-verified).

## Privacy

Your battery history, settings and logs never leave your phone. No accounts, analytics or ads. The only network access is to GitHub, to check for and download updates. [Privacy policy](PRIVACY.md).

## Good to know

> [!WARNING]
> Disabling thermal throttling or bypassing charging can heat your phone. Keep the temperature fuse on.

- Battery health, power and time left are estimates built from what your phone reports. Some phones expose more sensors than others.
- Kernel controls differ between vendors. The app applies only what your device supports and logs everything in **Settings → Logs**.
- A restart clears kernel tweaks. Turn off **Reapply on boot** to keep them cleared.

## Support

AndroidTweaker is built in spare time. If it helps you, [sponsor it on GitHub](https://github.com/sponsors/c0d3h01).

Found a bug? Open an [issue](https://github.com/c0d3h01/AndroidTweaker/issues) and attach the share from **Settings → Diagnostics**. Questions and device reports go to [Discussions](https://github.com/c0d3h01/AndroidTweaker/discussions).

## For developers

You need JDK 17+, Android SDK platform 37.2 with an NDK, and [Rust](https://rustup.rs).

```sh
make doctor   # check the JDK and Android SDK
make check    # quick tests
make debug    # build the debug APK
```

| Path | What it holds |
| --- | --- |
| [`app/`](app) | Android app: Compose screens, services, storage |
| [`domain/`](domain) | Pure Kotlin rules, models and parsers, tested without Android |
| [`engine/`](engine) | Rust engine that runs on the phone |
| [`measure/`](measure) | Rust library the app loads for its own measuring |
| [`docs/`](docs) | [Architecture](docs/ARCHITECTURE.md), [tweaks explained](docs/TWEAKS.md) and [tweak scripts](docs/SCRIPTS.md) |

Start with [Contributing](CONTRIBUTING.md). See also [Security](SECURITY.md) and [Notices](THIRD_PARTY_NOTICES.md).

## License

[MIT](LICENSE) © c0d3h01. Bundled fonts use the SIL Open Font License; see [notices](THIRD_PARTY_NOTICES.md).
