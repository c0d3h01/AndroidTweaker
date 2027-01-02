package com.c0d3h01.androidtweaker.screenshots

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.app.AppNavigation
import com.c0d3h01.androidtweaker.app.TopLevel
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.device.DeviceContent
import com.c0d3h01.androidtweaker.feature.device.MonitorContent
import com.c0d3h01.androidtweaker.feature.guide.UserGuide
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.settings.UpdateActions
import com.c0d3h01.androidtweaker.feature.settings.UpdateRow
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.AdvancedContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.GroupsContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRuleContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRulesContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.SmartContent
import com.c0d3h01.androidtweaker.feature.tune.pages.AppPickerSheet
import com.c0d3h01.androidtweaker.feature.tune.pages.FeatureContent
import com.c0d3h01.androidtweaker.feature.tune.pages.PickerKind
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepingAppsContent
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.theme.AppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders key screens with fixture state on the JVM. Images land in
 * app/build/outputs/roborazzi and are used for docs and visual review.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "w411dp-h1600dp-xxhdpi")
class ScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val quietBattery = QuietBattery()
  private val tune = RecordingTune()
  private val home = RecordingHome()

  private fun shoot(name: String, dark: Boolean = true, top: TopLevel? = null, content: @Composable () -> Unit) {
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), Profile.PERFORMANCE) {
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

  @Test fun home() = shoot("01-home-dark", top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, home) }

  @Test fun homeLight() = shoot("02-home-light", dark = false, top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, home) }

  @Test fun battery() = shoot("03-battery-dark", top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, quietBattery) }

  @Test fun batteryLight() = shoot("04-battery-light", dark = false, top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, quietBattery) }

  @Test fun tweaks() = shoot("05-tweaks", top = TopLevel.TUNE) { TuneContent(Fixtures.tune) {} }

  @Test fun advanced() = shoot("05a-advanced", top = TopLevel.TUNE) { AdvancedContent(Fixtures.tune, tune, {}) {} }

  @Test fun advancedEdited() = shoot("05b-advanced-edited", top = TopLevel.TUNE) {
    val applied = Fixtures.selection.copy(applied = com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings(cpuCeiling = 60))
    AdvancedContent(Fixtures.tune.copy(selection = applied), tune, {}) {}
  }
  @Test fun groups() = shoot("05c-tune-groups", top = TopLevel.TUNE) { GroupsContent(Profile.PERFORMANCE, Fixtures.tune, tune) {} }

  /** One page per test run would restart Compose eight times, so the pages take turns. */
  @Test fun featurePages() {
    var category by mutableStateOf(com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.CHARGING)
    compose.setContent {
      AppTheme(AppSettings(theme = ThemeMode.DARK)) {
        AppNavigation(TopLevel.TUNE, onSelect = {}) {
          androidx.compose.runtime.key(category) { FeatureContent(category, Fixtures.tune, Fixtures.apps, tune, {}, {}) }
        }
      }
    }
    com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.entries.forEach {
      category = it
      compose.mainClock.advanceTimeBy(3_000)
      compose.onRoot().captureRoboImage("build/outputs/roborazzi/06-${it.name.lowercase()}.png")
    }
  }
  @Test fun automatic() = shoot("06b-automatic", top = TopLevel.TUNE) { SmartContent(Fixtures.tune, tune, {}) {} }
  @Test fun appRules() = shoot("06c-app-rules", top = TopLevel.TUNE) {
    AppRulesContent(Fixtures.tune.auto.apps, Fixtures.apps, { null }, {}, Fixtures.tune.detected) {}
  }
  @Test fun sleepingApps() = shoot("06e-sleeping-apps", top = TopLevel.TUNE) { SleepingAppsContent(Fixtures.sleeping, RecordingSleep()) {} }
  @Test fun appRule() = shoot("06d-app-rule", top = TopLevel.TUNE) {
    AppRuleContent("com.game.one", "Game One", Fixtures.tune.auto.apps["com.game.one"], { null }, {}) {}
  }

  @Test fun device() = shoot("07-device", top = TopLevel.HOME) { DeviceContent(Fixtures.device, {}) {} }

  @Test fun deviceLight() = shoot("13-device-light", dark = false, top = TopLevel.SETTINGS) { DeviceContent(Fixtures.device, {}) {} }

  @Test fun accessSheet() = shootSheet("14-access-sheet") {
    com.c0d3h01.androidtweaker.app.AccessSheet(Need.SHELL, com.c0d3h01.androidtweaker.domain.access.AccessMode.NONE, false, false, {}, {}, {}, {})
  }

  @Test fun appPicker() = shootSheet("15-app-picker") {
    AppPickerSheet(PickerKind.HEAVY, Fixtures.apps, setOf("com.game.one"), { null }, {}, {})
  }

  private fun shootSheet(name: String, sheet: @Composable () -> Unit) {
    compose.setContent { AppTheme(AppSettings(theme = ThemeMode.DARK)) { sheet() } }
    compose.mainClock.advanceTimeBy(3_000)
    compose.onAllNodes(androidx.compose.ui.test.isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/$name.png")
  }

  @Test fun monitorWithoutShellShowsWhatTheAppCanRead() {
    val hidden = Fixtures.device.copy(mode = com.c0d3h01.androidtweaker.domain.access.AccessMode.NONE, snapshot = Fixtures.device.snapshot!!.copy(thermal = emptyList()))
    shoot("08b-monitor-no-shell") { MonitorContent(hidden) {} }
    compose.onNodeWithText("Connect").assertDoesNotExist()
    compose.onNodeWithText("Memory").assertIsDisplayed()
  }

  @Test fun monitor() = shoot("08-live-monitor") { MonitorContent(Fixtures.device) {} }

  // Small phone with large text.
  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneTune() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("09-small-tweaks", top = TopLevel.TUNE) { TuneContent(Fixtures.tune) {} }
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneHome() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("10-small-home", top = TopLevel.HOME) { HomeContent(Fixtures.home, {}, home) }
  }

  /** The pages with the tightest layouts, on one kind of phone or theme. */
  private fun variants(name: String, dark: Boolean) {
    val heat = com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.HEAT
    val pages = listOf<Pair<String, @Composable () -> Unit>>(
      "home" to { HomeContent(Fixtures.home, {}, home) },
      "advanced" to { AdvancedContent(Fixtures.tune, tune, {}) {} },
      "tweaks" to { TuneContent(Fixtures.tune) {} },
      "heat" to { FeatureContent(heat, Fixtures.tune, Fixtures.apps, tune, {}, {}) },
    )
    var page by mutableStateOf(pages.first())
    compose.setContent {
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT), Profile.PERFORMANCE) {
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
  fun tabletBattery() = shoot("11-tablet-battery", top = TopLevel.BATTERY) { BatteryContent(Fixtures.battery, {}, quietBattery) }

  @Test fun settings() = shoot("16-settings", top = TopLevel.SETTINGS) {
    val none = object : com.c0d3h01.androidtweaker.feature.settings.SettingsActions {
      override fun update(change: (AppSettings) -> AppSettings) = Unit
      override fun openNotificationSettings() = Unit
      override fun openUrl(url: String) = Unit
      override fun openSponsors() = Unit
    }
    val state = com.c0d3h01.androidtweaker.feature.settings.SettingsUiState(app = AppSettings(), mode = com.c0d3h01.androidtweaker.domain.access.AccessMode.ROOT)
    com.c0d3h01.androidtweaker.feature.settings.SettingsContent(state, { UpdateRow("3.6.0", UpdateState.UpToDate(0), NoUpdates) }, {}, {}, {}, {}, none)
  }

  @Test fun updateRow() = shoot("12-update-row", dark = false) {
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
      Section { UpdateRow("3.0.3", UpdateState.Available(Fixtures.update), NoUpdates) }
      Section { UpdateRow("3.0.3", UpdateState.Downloading(Fixtures.update, 0.42f), NoUpdates) }
      Section { UpdateRow("3.1.0", UpdateState.UpToDate(0), NoUpdates) }
    }
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun headerAndTabsStayVisibleWhileScrolling() {
    compose.setContent {
      var selection by remember { mutableStateOf(TopLevel.HOME) }
      AppTheme(AppSettings(theme = ThemeMode.DARK)) {
        AppNavigation(selection, onSelect = { selection = it }) {
          Page(title = "Pinned header") {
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
        AppNavigation(TopLevel.HOME, onSelect = {}) { androidx.compose.runtime.key(shown.first) { HomeContent(shown.second, {}, home) } }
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

  @Test fun guideGoesThroughFourStepsAndCloses() {
    var closed = false
    compose.setContent { AppTheme(AppSettings()) { UserGuide { closed = true } } }
    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("Choose a mode").assertIsDisplayed()
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/docs/quick-guide.png")
    repeat(2) { compose.onNodeWithText("Next").performClick() }
    compose.onNodeWithText("Done").performClick()
    compose.runOnIdle { assertTrue(closed) }
  }

  @Test fun monitorExplainsItsMeasurements() {
    compose.setContent { AppTheme(AppSettings()) { MonitorContent(Fixtures.device) {} } }
    compose.onNodeWithText("About").performClick()
    compose.onNodeWithText("About CPU usage").assertIsDisplayed()
    compose.onNodeWithContentDescription("Close").performClick()
    compose.onNodeWithText("About CPU usage").assertDoesNotExist()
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
