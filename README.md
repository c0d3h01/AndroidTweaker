<div align="center">

<img src="branding/banner-readme.svg" alt="AndroidTweaker" width="720" />

**Know your battery. Tune your phone.**

Live battery stats, health and smart alerts on any Android phone. Add root for performance profiles, charge limits and thermal control.

[![Latest release](https://img.shields.io/github/v/release/c0d3h01/AndroidTweaker?sort=semver&display_name=tag&label=release)](https://github.com/c0d3h01/AndroidTweaker/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/c0d3h01/AndroidTweaker/total)](https://github.com/c0d3h01/AndroidTweaker/releases)
[![Android checks](https://github.com/c0d3h01/AndroidTweaker/actions/workflows/android.yml/badge.svg)](https://github.com/c0d3h01/AndroidTweaker/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue)](LICENSE)
[![Sponsor](https://img.shields.io/github/sponsors/c0d3h01?label=sponsor&logo=github)](https://github.com/sponsors/c0d3h01)

[**Download the latest APK**](https://github.com/c0d3h01/AndroidTweaker/releases/latest) · [Features](docs/features.md) · [Privacy](PRIVACY.md) · [Changelog](CHANGELOG.md)

Android 8.0+ · phones, tablets and foldables · free, open source, no ads, no tracking

</div>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home: battery level, profile switch and quick actions" width="230" />
  <img src="docs/screenshots/battery.png" alt="Battery: live level, power, temperature, current and voltage" width="230" />
  <img src="docs/screenshots/tune-features.png" alt="Tweaks: charge limit, charging bypass and temperature fuse" width="230" />
</p>

## Why AndroidTweaker

- **See what your battery is really doing.** Live power, temperature, health estimate and charge quality, with history you can export.
- **Get told before it matters.** Alarms for full, low, a target level, hot and cold, plus charge and weekly reports.
- **One tap to tune.** Battery, Balanced or Performance profiles, applied per CPU cluster and reapplied after every reboot.
- **Charge kinder.** Charge limits, charging bypass and a temperature fuse protect the battery over time.
- **Made for Android.** Material 3 Expressive design that follows your wallpaper and adapts to tablets and foldables.

## What you get

| | No root | Shizuku | Root |
| --- | :---: | :---: | :---: |
| Live battery stats, health, alarms, history, widget and Quick Settings tile | ✓ | ✓ | ✓ |
| Device overview and live CPU, GPU, thermal and memory monitor | ✓ | ✓ | ✓ |
| Doze, network, display, per-app game modes, bloat removal | | ✓ | ✓ |
| Battery / Balanced / Performance kernel profiles, reapplied at boot | | | ✓ |
| Charge limit, charging bypass, temperature fuse, thermal control | | | ✓ |

Every screen is covered in the [feature guide](docs/features.md).

## Install

1. Download the APK from the [latest release](https://github.com/c0d3h01/AndroidTweaker/releases/latest) and open it.
2. Allow your browser or file manager to install apps when Android asks.
3. Optional: connect **root** (Magisk, KernelSU, APatch) or **[Shizuku](https://shizuku.rikka.app/)** from the access pill on Home.

The app checks for new stable releases once a day, verifies each download and asks before installing. To check a download yourself, keep the APK and its `.sha256` file together and run `sha256sum -c *.apk.sha256`.

## Privacy

Your battery history, settings and logs never leave your phone. No accounts, analytics or ads. The only network access is to GitHub, to check for and download updates. [Privacy policy](PRIVACY.md).

## Good to know

- Battery health, power and time left are estimates built from what your phone reports. Some phones expose more sensors than others.
- Kernel controls differ between vendors. The app applies only what your device supports and logs everything in **Settings → Logs**.
- Disabling thermal throttling or bypassing charging can heat your phone. Keep the temperature fuse on.

## Support

AndroidTweaker is built in spare time. If it helps you, [sponsor it on GitHub](https://github.com/sponsors/c0d3h01).

Found a bug? Open an [issue](https://github.com/c0d3h01/AndroidTweaker/issues) and attach the share from **Settings → Diagnostics**. Questions and device reports go to [Discussions](https://github.com/c0d3h01/AndroidTweaker/discussions).

## For developers

Kotlin · Jetpack Compose Material 3 · Hilt · DataStore · Room · WorkManager. Pure logic lives in `:domain`, Android code in `:app`.

```sh
make doctor     # check JDK 17+ and Android SDK platform 37.2
make check      # quick domain + app tests and shell checks
make check-all  # everything CI runs, including screen rendering
make debug      # build the debug APK
make release    # build and stage the signed app/release/androidtweaker.apk
```

[Architecture](docs/architecture/README.md) · [Compatibility](docs/architecture/compatibility.md) · [Shell engine](docs/architecture/engine-assets.md) · [Releasing](docs/releasing.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Notices](THIRD_PARTY_NOTICES.md)

## License

[MIT](LICENSE) © c0d3h01. Bundled fonts use the SIL Open Font License; see [notices](THIRD_PARTY_NOTICES.md).
