package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextOverflow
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

/** Real phone-sized frames (411x891 dp) used in README and docs/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class DocsScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val battery = object : BatteryActions {
    override fun refreshUsage() = Unit
    override fun openUsageAccess() = Unit
    override fun setMonitoring(on: Boolean) = Unit
    override fun update(change: (BatterySettings) -> BatterySettings) = Unit
    override fun deleteHistory() = Unit
    override fun exportCsv(title: String) = Unit
    override fun exportBackup(title: String) = Unit
  }
  private val tune = object : TuneActions {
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
  private val home = object : HomeActions {
    override fun apply(profile: Profile) = Unit
    override fun run(command: EngineCommand) = Unit
  }

  private fun shoot(name: String, top: TopLevel?, dark: Boolean = true, content: @Composable () -> Unit) {
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, dynamicColor = false)) {
        if (top == null) content() else NavigationSuiteScaffold(
          navigationSuiteItems = {
            TopLevel.entries.forEach { t ->
              item(
                selected = t == top, onClick = {},
                icon = { Icon(if (t == top) t.selectedIcon else t.icon, null) },
                label = { Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
            }
          },
          containerColor = MaterialTheme.colorScheme.surface,
        ) { content() }
      }
    }
    compose.mainClock.advanceTimeBy(3_000)
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/docs/$name.png")
  }

  @Test fun home() = shoot("home", TopLevel.HOME) { HomeContent(Fixtures.home, {}, home) }
  @Test fun homeLight() = shoot("home-light", TopLevel.HOME, dark = false) { HomeContent(Fixtures.home, {}, home) }
  @Test fun battery() = shoot("battery", TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, battery) }
  @Test fun profiles() = shoot("tune-profiles", TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, tune) }
  @Test fun features() = shoot("tune-features", TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 1, tune) }
  @Test fun auto() = shoot("tune-auto", TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 2, tune) }
  @Test fun device() = shoot("device", TopLevel.DEVICE) { DeviceContent(Fixtures.device) {} }
  @Test fun monitor() = shoot("live-monitor", null) { MonitorContent(Fixtures.device) {} }
}
