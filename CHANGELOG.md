# Changelog

All notable changes to AndroidTweaker. Versions follow [semantic versioning](https://semver.org); only stable `vX.Y.Z` releases reach the in-app updater.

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

[3.1.0]: https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.1.0
