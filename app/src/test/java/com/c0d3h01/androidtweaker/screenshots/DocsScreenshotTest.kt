package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.c0d3h01.androidtweaker.app.AppNavigation
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.device.DeviceContent
import com.c0d3h01.androidtweaker.feature.device.MonitorContent
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.AdvancedContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.SmartContent
import com.c0d3h01.androidtweaker.feature.tune.pages.FeatureContent
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Real phone-sized frames (411x891 dp) used in README and docs/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class DocsScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val battery = QuietBattery()
  private val tune = RecordingTune()
  private val home = RecordingHome()

  private fun shoot(name: String, top: TopLevel, dark: Boolean = true, content: @Composable () -> Unit) {
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), Profile.PERFORMANCE) {
        AppNavigation(top, onSelect = {}) { content() }
      }
    }
    compose.mainClock.advanceTimeBy(3_000)
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/docs/$name.png")
  }

  @Test fun home() = shoot("home", TopLevel.HOME) { HomeContent(Fixtures.home, {}, home) }
  @Test fun homeLight() = shoot("home-light", TopLevel.HOME, dark = false) { HomeContent(Fixtures.home, {}, home) }
  @Test fun battery() = shoot("battery", TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, battery) }
  @Test fun tweaks() = shoot("tweaks", TopLevel.TUNE) { TuneContent(Fixtures.tune) {} }
  @Test fun automatic() = shoot("automatic", TopLevel.TUNE) { SmartContent(Fixtures.tune, tune, {}) {} }
  @Test fun charging() = shoot("charging", TopLevel.TUNE) { FeatureContent(FeatureCategory.CHARGING, Fixtures.tune, Fixtures.apps, tune, {}) {} }
  @Test fun advanced() = shoot("advanced", TopLevel.TUNE) { AdvancedContent(Fixtures.tune, tune, {}) {} }
  @Test fun device() = shoot("device", TopLevel.HOME) { DeviceContent(Fixtures.device, {}) {} }
  @Test fun monitor() = shoot("live-monitor", TopLevel.HOME) { MonitorContent(Fixtures.device) {} }
}
