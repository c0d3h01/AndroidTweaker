<div align="center">

<img src="branding/banner-readme.svg" alt="AndroidTweaker" width="720" />

# AndroidTweaker

### Know your battery. Tune your phone.

Live battery stats, health and smart alerts on any Android phone. Root unlocks performance profiles, charge limits and thermal controls. Shizuku supports selected system settings. Free, open source, no ads, no tracking.

[![Latest release](https://img.shields.io/github/v/release/c0d3h01/AndroidTweaker?sort=semver&display_name=tag&label=release)](https://github.com/c0d3h01/AndroidTweaker/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/c0d3h01/AndroidTweaker/total)](https://github.com/c0d3h01/AndroidTweaker/releases)
[![Android checks](https://github.com/c0d3h01/AndroidTweaker/actions/workflows/android.yml/badge.svg)](https://github.com/c0d3h01/AndroidTweaker/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Sponsor](https://img.shields.io/github/sponsors/c0d3h01?label=sponsor&logo=github)](https://github.com/sponsors/c0d3h01)

Android 8.0 and newer · phones, tablets and foldables · free and open source

[**Download the latest APK**](https://github.com/c0d3h01/AndroidTweaker/releases/latest) · [Features](docs/features.md) · [Privacy](PRIVACY.md) · [Changelog](CHANGELOG.md)

</div>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home: battery ring, quick profile switch, quick actions and relative CPU clock speed" width="230" />
  <img src="docs/screenshots/battery.png" alt="Battery: live dial, power, temperature, current and voltage, 24-hour level chart" width="230" />
  <img src="docs/screenshots/tune-profiles.png" alt="Tweaks: Battery, Balanced and Performance profiles with per-group switches" width="230" />
</p>

## What it does

| | Without root | With Shizuku | With root |
| --- | :---: | :---: | :---: |
| Live battery dial, power, current, voltage, temperature | ✓ | ✓ | ✓ |
| Health estimate, charge quality, drain, screen-on and deep-sleep time | ✓ | ✓ | ✓ |
| Alarms (full, low, target level, hot, cold) and reports | ✓ | ✓ | ✓ |
| History with CSV/JSON export, widget, Quick Settings tile | ✓ | ✓ | ✓ |
| Device overview and live CPU, GPU, thermal and memory monitor | ✓ | ✓ | ✓ |
| Doze, network, display, per-app game modes, bloat removal | | ✓ | ✓ |
| Battery / Balanced / Performance kernel profiles, reapplied at boot | | | ✓ |
| Charge limit, charging bypass, temperature fuse, thermal control | | | ✓ |

Home opens battery usage, performance profiles and device details. The other three tabs are **Tweaks**, **Battery** and **Settings**. The first-launch guide is also available under **Settings → Quick guide**.

See the [feature guide](docs/features.md) for details on each screen.

## Install

1. Download the APK from the [latest stable release](https://github.com/c0d3h01/AndroidTweaker/releases/latest).
2. Open it and allow your browser or file manager to install apps when Android asks.
3. Optional: connect **root** (Magisk, KernelSU, APatch) or **[Shizuku](https://shizuku.rikka.app/)** from the access pill on the Home screen.

Each release includes a `.sha256` file. To verify a download, keep both files in the same folder and run `sha256sum -c *.apk.sha256`.

### Updates

AndroidTweaker checks GitHub once a day for updates. Stable releases are the default. Turn on **Beta updates** in **Settings → Updates** to try prereleases from the [releases page](https://github.com/c0d3h01/AndroidTweaker/releases). Switching back to stable waits for a stable build that can upgrade your installation. The app verifies the checksum and signature, and you confirm every install. You can turn automatic checks off in the same screen.

## Privacy

Battery history, settings and logs stay on your phone. The app has no accounts, analytics or ads. The updater contacts GitHub to check for releases and download an APK when you choose to update. Read the full [privacy policy](PRIVACY.md).

## Support the project

AndroidTweaker is built and maintained in spare time. If it helps you, please consider [sponsoring on GitHub](https://github.com/sponsors/c0d3h01). It's also linked from Settings → Support development.

Bug reports and feature requests are welcome in [Issues](https://github.com/c0d3h01/AndroidTweaker/issues). Please attach the share from **Settings → Diagnostics**. Questions and device reports go to [Discussions](https://github.com/c0d3h01/AndroidTweaker/discussions).

## Good to know

- Battery figures such as health, power and time left are estimates built from what your phone reports. Some phones expose more sensors than others.
- Kernel profiles and charging controls write to device nodes that differ between vendors. The app applies only what it finds, and it keeps a log in Settings → Logs.
- Disabling thermal throttling or bypassing charging can heat your phone. Watch the battery temperature, and use the temperature fuse.
- Charging rules are enforced by the background monitor. Pausing the monitor releases any hold.

## For developers

Kotlin · Jetpack Compose Material 3 · Hilt · DataStore · Room · WorkManager. Pure logic lives in the `:domain` module and the Android code in `:app`.

```sh
make doctor     # check JDK 17+ and Android SDK platform 37.2
make check      # domain + app tests (including screenshot rendering) and shell checks
make debug      # build app/build/outputs/apk/debug/app-debug.apk
make release    # build and stage the signed app/release/androidtweaker.apk
```

- [Architecture](docs/architecture/README.md) and [compatibility contracts](docs/architecture/compatibility.md)
- [Bundled shell engine](docs/architecture/engine-assets.md)
- [Releasing](docs/releasing.md) — branch and version requirements for stable and beta publication
- [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)

## License

[MIT](LICENSE) © c0d3h01. Bundled fonts are under the SIL Open Font License; see [notices](THIRD_PARTY_NOTICES.md).
