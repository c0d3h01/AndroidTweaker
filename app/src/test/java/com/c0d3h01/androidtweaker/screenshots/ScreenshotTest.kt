package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.battery.BatteryActions
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.device.DeviceContent
import com.c0d3h01.androidtweaker.feature.device.MonitorContent
import com.c0d3h01.androidtweaker.feature.home.HomeActions
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RuntimeEnvironment
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.settings.UpdateActions
import com.c0d3h01.androidtweaker.feature.settings.UpdateCard

/**
 * Renders key screens with fixture state on the JVM. Images land in
 * app/build/outputs/roborazzi and are used for docs and visual review.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
class ScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private object NoBattery : BatteryActions {
    override fun refreshUsage() = Unit
    override fun openUsageAccess() = Unit
    override fun setMonitoring(on: Boolean) = Unit
    override fun update(change: (BatterySettings) -> BatterySettings) = Unit
    override fun deleteHistory() = Unit
    override fun exportCsv(title: String) = Unit
    override fun exportBackup(title: String) = Unit
  }

  private object NoTune : TuneActions {
    override fun apply(profile: Profile) = Unit
    override fun run(command: EngineCommand) = Unit
    override fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings) = Unit
    override fun updateFeatures(change: (TuningSettings) -> TuningSettings) = Unit
    override fun setBootReapply(enabled: Boolean) = Unit
    override fun updateSmart(change: (com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings) -> com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings) = Unit
    override fun openUsageAccess() = Unit
    override fun loadApps() = Unit
    override fun icon(packageName: String): Drawable? = null
  }

  private object NoHome : HomeActions {
    override fun apply(profile: Profile) = Unit
    override fun run(command: EngineCommand) = Unit
  }

  private fun shoot(name: String, dark: Boolean = true, top: TopLevel? = null, content: @Composable () -> Unit) {
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, dynamicColor = false)) {
        if (top == null) {
          Box(Modifier.fillMaxSize()) { content() }
        } else {
          NavigationSuiteScaffold(
            navigationSuiteItems = {
              TopLevel.entries.forEach { t ->
                item(selected = t == top, onClick = {}, icon = { Icon(if (t == top) t.selectedIcon else t.icon, null) }, label = { Text(stringResource(t.label), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) })
              }
            },
            containerColor = MaterialTheme.colorScheme.surface,
          ) { content() }
        }
      }
    }
    compose.mainClock.advanceTimeBy(3_000)
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
  }

  @Test fun home() = shoot("01-home-dark", top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, NoHome) }

  @Test fun homeLight() = shoot("02-home-light", dark = false, top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, NoHome) }

  @Test fun battery() = shoot("03-battery-dark", top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, NoBattery) }

  @Test fun batteryLight() = shoot("04-battery-light", dark = false, top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, NoBattery) }

  @Test fun tuneProfiles() = shoot("05-tune-profiles", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, NoTune) }

  @Test fun tuneFeatures() = shoot("06-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 1, NoTune) }
  @Test fun tuneAuto() = shoot("06b-tune-auto", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 2, NoTune) }

  @Test fun device() = shoot("07-device", top = TopLevel.DEVICE) { DeviceContent(Fixtures.device) {} }

  @Test fun monitor() = shoot("08-live-monitor") { MonitorContent(Fixtures.device) {} }

  // Small phone with large text: wrapping chips, stacked profile cards, single-line safety.
  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneTune() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("09-small-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 1, NoTune) }
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneHome() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("10-small-home", top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, NoHome) }
  }

  // Tablet: navigation rail, four-column tiles, width-capped content.
  @Test @Config(qualifiers = "w900dp-h1400dp-xhdpi")
  fun tabletBattery() = shoot("11-tablet-battery", top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, NoBattery) }

  @Test fun updateCard() = shoot("12-update-card", dark = false) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
      UpdateCard("3.0.3", UpdateState.Available(Fixtures.update), true, 0, NoUpdates, betaUpdates = false)
      UpdateCard("3.0.3", UpdateState.Downloading(Fixtures.update, 0.42f), true, 0, NoUpdates, betaUpdates = true)
      UpdateCard("3.1.0", UpdateState.UpToDate(0), true, 0, NoUpdates, betaUpdates = false)
    }
  }

  private object NoUpdates : UpdateActions {
    override fun check() = Unit
    override fun download(info: UpdateInfo) = Unit
    override fun cancel() = Unit
    override fun install() = Unit
    override fun skip(info: UpdateInfo) = Unit
    override fun openPage(url: String) = Unit
    override fun setAutoCheck(enabled: Boolean) = Unit
    override fun setBetaUpdates(enabled: Boolean) = Unit
  }
}
