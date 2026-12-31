package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithContentDescription
import com.c0d3h01.androidtweaker.ui.components.UserGuide
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.c0d3h01.androidtweaker.app.AppNavigation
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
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
    override fun openAppInfo() = Unit
    override fun setMonitoring(on: Boolean) = Unit
    override fun update(change: (BatterySettings) -> BatterySettings) = Unit
    override fun deleteHistory() = Unit
    override fun exportCsv(title: String) = Unit
    override fun exportBackup(title: String) = Unit
  }

  private object NoTune : TuneActions {
    override fun apply(profile: Profile) = Unit
    override fun run(command: EngineCommand) = Unit
    override fun cancelCompile() = Unit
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
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
        if (top == null) {
          Box(Modifier.fillMaxSize()) { content() }
        } else {
          AppNavigation(top, onSelect = {}) { content() }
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

  @Test fun tuneProfiles() = shoot("05-tune-profiles", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, 0, NoTune) {} }

  @Test fun tuneEdited() = shoot("05b-tune-edited", top = TopLevel.TUNE) {
    val applied = Fixtures.selection.copy(applied = com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings(cpuCeiling = 60))
    TuneContent(Fixtures.tune.copy(selection = applied), 0, NoTune) {}
  }
  @Test fun groups() = shoot("05c-tune-groups", top = TopLevel.TUNE) { com.c0d3h01.androidtweaker.feature.tune.GroupsContent(Profile.PERFORMANCE, Fixtures.tune, NoTune) {} }

  @Test fun tuneFeatures() = shoot("06-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, 1, NoTune) {} }
  /** One page per test run would restart Compose eight times, so the pages take turns. */
  @Test fun featurePages() {
    var category by mutableStateOf(com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.CHARGING)
    compose.setContent {
      AppTheme(AppSettings(theme = ThemeMode.DARK)) {
        AppNavigation(TopLevel.TUNE, onSelect = {}) {
          androidx.compose.runtime.key(category) { com.c0d3h01.androidtweaker.feature.tune.FeatureContent(category, Fixtures.tune, Fixtures.apps, NoTune, {}, {}) }
        }
      }
    }
    com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.entries.forEach {
      category = it
      compose.mainClock.advanceTimeBy(3_000)
      compose.onRoot().captureRoboImage("build/outputs/roborazzi/06-${it.name.lowercase()}.png")
    }
  }
  @Test fun tuneAuto() = shoot("06b-tune-auto", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, 2, NoTune) {} }
  @Test fun appRules() = shoot("06c-app-rules", top = TopLevel.TUNE) {
    com.c0d3h01.androidtweaker.feature.tune.AppRulesContent(Fixtures.tune.auto.apps, Fixtures.apps, { null }, { _, _ -> }, onBack = {}, initiallyOpen = "com.game.one")
  }

  @Test fun device() = shoot("07-device", top = TopLevel.HOME) { DeviceContent(Fixtures.device, {}) {} }

  @Test fun deviceLight() = shoot("13-device-light", dark = false, top = TopLevel.SETTINGS) { DeviceContent(Fixtures.device, {}) {} }

  @Test fun accessSheet() = shootSheet("14-access-sheet") {
    com.c0d3h01.androidtweaker.app.AccessSheet(com.c0d3h01.androidtweaker.domain.access.AccessMode.NONE, false, false, false, {}, {}, {}, {})
  }

  @Test fun appPicker() = shootSheet("15-app-picker") {
    com.c0d3h01.androidtweaker.feature.tune.AppPickerSheet(com.c0d3h01.androidtweaker.feature.tune.PickerKind.HEAVY, Fixtures.apps, setOf("com.game.one"), { null }, {}, {})
  }

  private fun shootSheet(name: String, sheet: @Composable () -> Unit) {
    compose.setContent { AppTheme(AppSettings(theme = ThemeMode.DARK)) { sheet() } }
    compose.mainClock.advanceTimeBy(3_000)
    compose.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
  }

  @Test fun monitorWithoutShellOffersToConnect() {
    val hidden = Fixtures.device.copy(mode = com.c0d3h01.androidtweaker.domain.access.AccessMode.NONE, snapshot = Fixtures.device.snapshot!!.copy(thermal = emptyList()))
    shoot("08b-monitor-no-shell") { MonitorContent(hidden) {} }
    compose.onNodeWithText("Connect").assertIsDisplayed()
  }

  @Test fun monitor() = shoot("08-live-monitor") { MonitorContent(Fixtures.device) {} }

  // Small phone with large text.
  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneTune() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("09-small-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, 1, NoTune) {} }
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneHome() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("10-small-home", top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, NoHome) }
  }

  /** The pages with the tightest layouts, on one kind of phone or theme. */
  private fun variants(name: String, dark: Boolean) {
    val heat = com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.HEAT
    val pages = listOf<Pair<String, @Composable () -> Unit>>(
      "home" to { HomeContent(Fixtures.home, {}, NoHome) },
      "profiles" to { TuneContent(Fixtures.tune, 0, NoTune) {} },
      "features" to { TuneContent(Fixtures.tune, 1, NoTune) {} },
      "heat" to { com.c0d3h01.androidtweaker.feature.tune.FeatureContent(heat, Fixtures.tune, Fixtures.apps, NoTune, {}, {}) },
    )
    var page by mutableStateOf(pages.first())
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
        AppNavigation(TopLevel.TUNE, onSelect = {}) { androidx.compose.runtime.key(page.first) { page.second() } }
      }
    }
    pages.forEach {
      page = it
      compose.mainClock.advanceTimeBy(3_000)
      compose.onRoot().captureRoboImage("build/outputs/roborazzi/variants/$name-${it.first}.png")
    }
  }

  @Test fun lightVariants() = variants("light", dark = false)

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallVariants() {
    RuntimeEnvironment.setFontScale(1.3f)
    variants("small", dark = true)
  }

  @Test @Config(qualifiers = "w900dp-h1400dp-xhdpi")
  fun tabletVariants() = variants("tablet", dark = true)

  // Tablet: navigation rail, four-column tiles, width-capped content.
  @Test @Config(qualifiers = "w900dp-h1400dp-xhdpi")
  fun tabletBattery() = shoot("11-tablet-battery", top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, NoBattery) }

  @Test fun settings() = shoot("16-settings", top = TopLevel.SETTINGS) {
    val none = object : com.c0d3h01.androidtweaker.feature.settings.SettingsActions {
      override fun update(change: (AppSettings) -> AppSettings) = Unit
      override fun openNotificationSettings() = Unit
      override fun openUrl(url: String) = Unit
      override fun openSponsors() = Unit
    }
    val state = com.c0d3h01.androidtweaker.feature.settings.SettingsUiState(app = AppSettings(), mode = com.c0d3h01.androidtweaker.domain.access.AccessMode.ROOT)
    com.c0d3h01.androidtweaker.feature.settings.SettingsContent(state, { UpdateCard("3.6.0", UpdateState.UpToDate(0), true, 0, NoUpdates) }, {}, {}, {}, none)
  }

  @Test fun updateCard() = shoot("12-update-card", dark = false) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
      RowGroup { UpdateCard("3.0.3", UpdateState.Available(Fixtures.update), true, 0, NoUpdates) }
      RowGroup { UpdateCard("3.0.3", UpdateState.Downloading(Fixtures.update, 0.42f), true, 0, NoUpdates) }
      RowGroup { UpdateCard("3.1.0", UpdateState.UpToDate(0), true, 0, NoUpdates) }
    }
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun headerAndTabsStayVisibleWhileScrolling() {
    compose.setContent {
      var selection by remember { mutableStateOf(TopLevel.HOME) }
      AppTheme(AppSettings(theme = ThemeMode.DARK)) {
        AppNavigation(selection, onSelect = { selection = it }) {
          ScreenScaffold(title = "Pinned header") {
            items(40) { index -> androidx.compose.material3.Text("Scroll content $index") }
          }
        }
      }
    }
    compose.onNode(hasScrollAction()).performScrollToIndex(18)
    compose.onNodeWithText("Pinned header").assertIsDisplayed()
    assertEquals(listOf(TopLevel.HOME, TopLevel.TUNE, TopLevel.BATTERY, TopLevel.SETTINGS), TopLevel.entries)
    compose.onNodeWithText("Tweaks").performClick().assertIsSelected()
    compose.onNodeWithText("Battery").performClick().assertIsSelected()
  }

  /** Every profile, and a charging phone with a limit, on one phone screen each. */
  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun homeInEveryProfile() {
    val charging = Fixtures.reading.copy(status = com.c0d3h01.androidtweaker.domain.battery.BatteryStatus.CHARGING, plugged = com.c0d3h01.androidtweaker.domain.battery.Plugged.AC)
    val states = Profile.entries.map { it.name.lowercase() to homeOn(it) } +
      ("charging" to homeOn(Profile.BALANCED).copy(reading = charging, chargeLimit = 80)) +
      ("no-access" to homeOn(null).copy(mode = com.c0d3h01.androidtweaker.domain.access.AccessMode.NONE, snapshot = null))
    var shown by mutableStateOf(states.first())
    var dark by mutableStateOf(false)
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), shown.second.runningProfile) {
        AppNavigation(TopLevel.HOME, onSelect = {}) { androidx.compose.runtime.key(shown.first) { HomeContent(shown.second, {}, NoHome) } }
      }
    }
    listOf(false, true).forEach { night ->
      states.forEach {
        dark = night
        shown = it
        compose.mainClock.advanceTimeBy(4_000)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/home/${if (night) "dark" else "light"}-${it.first}.png")
      }
    }
  }

  private fun homeOn(profile: Profile?) = Fixtures.home.copy(
    selection = Fixtures.selection.copy(code = profile?.code ?: -1), smart = com.c0d3h01.androidtweaker.core.automation.SmartStatus(),
  )

  @Test fun guideSupportsBackAndCompletion() {
    var closed = false
    compose.setContent { AppTheme(AppSettings()) { UserGuide { closed = true } } }
    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("Choose a performance profile").assertIsDisplayed()
    compose.onNodeWithText("Tweaks → Profiles, Features or Smart switching").assertIsDisplayed()
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/docs/quick-guide.png")
    compose.onNodeWithText("Back").performClick()
    compose.onNodeWithText("Start with your phone").assertIsDisplayed()
    repeat(3) { compose.onNodeWithText("Next").performClick() }
    compose.onNodeWithText("Done").performClick()
    compose.runOnIdle { assertTrue(closed) }
  }

  @Test fun monitorExplainsItsMeasurements() {
    compose.setContent { AppTheme(AppSettings()) { MonitorContent(Fixtures.device) {} } }
    compose.onNodeWithContentDescription("About CPU usage").performClick()
    compose.onNodeWithText("OK").performClick()
    compose.onNodeWithContentDescription("About CPU usage").assertIsDisplayed()
  }

  private object NoUpdates : UpdateActions {
    override fun check() = Unit
    override fun download(info: UpdateInfo) = Unit
    override fun cancel() = Unit
    override fun install() = Unit
    override fun skip(info: UpdateInfo) = Unit
    override fun openPage(url: String) = Unit
    override fun setAutoCheck(enabled: Boolean) = Unit
  }
}
