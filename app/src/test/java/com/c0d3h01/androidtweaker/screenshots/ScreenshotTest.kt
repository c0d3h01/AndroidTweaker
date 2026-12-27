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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithContentDescription
import com.c0d3h01.androidtweaker.ui.components.UserGuide
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.text.TextLayoutResult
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
import org.junit.Assert.assertFalse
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
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.feature.settings.AppearanceCard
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
      AppTheme(AppSettings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, dynamicColor = false)) {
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

  @Test fun tuneProfiles() = shoot("05-tune-profiles", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, NoTune) }

  @Test fun tuneEdited() = shoot("05b-tune-edited", top = TopLevel.TUNE) {
    val applied = Fixtures.selection.copy(applied = com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings(cpuCeiling = 60))
    TuneContent(Fixtures.tune.copy(selection = applied), emptyList(), 0, NoTune)
  }
  @Test fun tuneFeatures() = shoot("06-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 1, NoTune) }
  @Test @Config(sdk = [30])
  fun perAppModesAreHiddenBeforeAndroid12() {
    var features by mutableStateOf(TuningSettings())
    fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size
    compose.setContent {
      AppTheme(AppSettings()) {
        androidx.compose.foundation.layout.Column {
          com.c0d3h01.androidtweaker.feature.tune.FeaturesPanel(Fixtures.tune.copy(features = features), {}, NoTune)
        }
      }
    }
    assertEquals(listOf(0, 0, 1), listOf("Per-app modes", "Apply app modes", "Run misc tweaks").map(::count))
    // A list from an earlier version can still be emptied.
    features = TuningSettings(heavyApps = setOf("com.game.one"))
    assertEquals(1, count("Per-app modes"))
  }
  @Test fun tuneAuto() = shoot("06b-tune-auto", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 2, NoTune) }
  @Test fun appRules() = shoot("06c-app-rules") {
    androidx.compose.material3.Surface {
      androidx.compose.foundation.layout.Column {
        com.c0d3h01.androidtweaker.feature.tune.AppRulesContent(Fixtures.tune.auto.apps, Fixtures.apps, { null }, { _, _ -> }, initiallyOpen = "com.game.one")
      }
    }
  }

  @Test fun device() = shoot("07-device", top = TopLevel.HOME) { DeviceContent(Fixtures.device, {}) {} }

  @Test fun monitor() = shoot("08-live-monitor") { MonitorContent(Fixtures.device) {} }

  // Small phone with large text: wrapping chips, stacked profile cards, single-line safety.
  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun smallPhoneTune() {
    RuntimeEnvironment.setFontScale(1.3f)
    shoot("09-small-tune-features", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 1, NoTune) }
  }

  // Profile titles must stay on one line: all in one row where they fit, else two by two, else stacked.
  @Test @Config(qualifiers = "w840dp-h960dp-xhdpi")
  fun profileCardsShareARowWhenTitlesFit() {
    shoot("09b-tune-profiles-840dp", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, NoTune) }
    assertProfileCards(sideBySide = true)
  }

  @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun profileCardsTakeTwoRowsOnPhones() {
    shoot("09c-tune-profiles-411dp", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, NoTune) }
    assertProfileCards(sideBySide = false)
  }

  @Test @Config(qualifiers = "w600dp-h960dp-xhdpi")
  fun profileCardsStackWithLargeText() {
    RuntimeEnvironment.setFontScale(2f)
    shoot("09d-tune-profiles-large-text", top = TopLevel.TUNE) { TuneContent(Fixtures.tune, emptyList(), 0, NoTune) }
    assertProfileCards(sideBySide = false)
  }

  private fun assertProfileCards(sideBySide: Boolean) {
    val nodes = listOf("Balanced", "Performance").map { compose.onNodeWithText(it, useUnmergedTree = true).fetchSemanticsNode() }
    nodes.forEach { node ->
      val layouts = mutableListOf<TextLayoutResult>()
      node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
      assertEquals(1, layouts.single().lineCount)
      assertFalse(layouts.single().isLineEllipsized(0))
    }
    val (balanced, performance) = nodes.map { it.boundsInRoot }
    assertEquals(sideBySide, performance.left > balanced.right)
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
      UpdateCard("3.0.3", UpdateState.Available(Fixtures.update), true, 0, NoUpdates)
      UpdateCard("3.0.3", UpdateState.Downloading(Fixtures.update, 0.42f), true, 0, NoUpdates)
      UpdateCard("3.1.0", UpdateState.UpToDate(0), true, 0, NoUpdates)
    }
  }

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun glassHeaderAndDockStayVisibleWhileScrolling() {
    compose.setContent {
      var selection by remember { mutableStateOf(TopLevel.HOME) }
      AppTheme(AppSettings(theme = ThemeMode.DARK, dynamicColor = false)) {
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

  @Test
  @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun paletteAndBarStylesPreviewLive() {
    compose.setContent {
      var settings by remember { mutableStateOf(AppSettings(theme = ThemeMode.DARK, dynamicColor = false)) }
      AppTheme(settings) {
        AppNavigation(TopLevel.SETTINGS, onSelect = {}) {
          ScreenScaffold(title = "Appearance") {
            item { AppearanceCard(settings) { change -> settings = change(settings) } }
          }
        }
      }
    }
    compose.onNodeWithText("Clear").assertIsSelected()
    compose.onNodeWithText("Frosted").performClick().assertIsSelected()
    compose.onNodeWithText("Glacier").performClick().assertIsSelected()
    compose.onNodeWithText("Clear").performClick().assertIsSelected()
    compose.mainClock.advanceTimeBy(600)
    compose.onRoot().captureRoboImage("build/outputs/roborazzi/docs/appearance-glacier.png")
  }

  @Test fun guideSupportsBackAndCompletion() {
    var closed = false
    compose.setContent { AppTheme(AppSettings()) { UserGuide { closed = true } } }
    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("Choose a performance profile").assertIsDisplayed()
    compose.onNodeWithText("Tweaks → Profiles, Features, or Auto").assertIsDisplayed()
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
