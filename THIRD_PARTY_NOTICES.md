# Third-party notices

AndroidTweaker's own source is released under the [MIT License](LICENSE). The APK also contains the following third-party components, each under its own license.

## Fonts

| Files | Copyright | License |
| --- | --- | --- |
| `app/src/main/res/font/inter.ttf` | © 2016 The Inter Project Authors ([rsms/inter](https://github.com/rsms/inter)) | [SIL Open Font License 1.1](https://openfontlicense.org) |
| `app/src/main/res/font/jetbrains_mono_*.ttf` | © 2020 The JetBrains Mono Project Authors ([JetBrains/JetBrainsMono](https://github.com/JetBrains/JetBrainsMono)) | [SIL Open Font License 1.1](https://openfontlicense.org) |

## Libraries bundled in the app

| Component | License |
| --- | --- |
| AndroidX (Activity, Core, Compose UI/Foundation/Material 3, Lifecycle, Navigation, DataStore, Room, WorkManager, Glance, Hilt integration, SplashScreen) | Apache License 2.0 |
| Material Icons | Apache License 2.0 |
| [Haze](https://github.com/chrisbanes/haze) | Apache License 2.0 |
| Dagger / Hilt | Apache License 2.0 |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization, kotlinx.collections.immutable | Apache License 2.0 |
| [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (`dev.rikka.shizuku:api`, `provider`) | Apache License 2.0 |
| Rust standard library, [`libc`](https://github.com/rust-lang/libc) crate (in `libtweaker.so`), [`jni-sys`](https://github.com/jni-rs/jni-sys) crate (in `libmeasure.so`) | MIT or Apache License 2.0 |

Exact versions are pinned in [`gradle/libs.versions.toml`](gradle/libs.versions.toml). The Apache License 2.0 text is available at <https://www.apache.org/licenses/LICENSE-2.0>.

## Build and test only (not shipped)

JUnit 4 (EPL 1.0), Robolectric (MIT), Roborazzi (Apache 2.0), kotlinx-coroutines-test (Apache 2.0).
