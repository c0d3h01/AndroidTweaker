package com.c0d3h01.androidtweaker.screenshots

import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.AppMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.ModeState
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.*
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.pages.FeatureContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class FeaturesTest : UiTest() {
  private val tune = RecordingTune()
  private val opened = mutableListOf<Route>()
  private val res: Resources get() = RuntimeEnvironment.getApplication().resources

  private fun page(category: FeatureCategory, state: TuneUiState = Fixtures.tune) =
    show { FeatureContent(category, state, Fixtures.apps, tune, onBack = {}, onOpen = { opened += it }) }

  @Test fun summariesSayWhatIsOn() {
    val f = Fixtures.tune.features
    assertEquals("Stops at 80%", CHARGING.summary(f, res))
    assertEquals("Protected", HEAT.summary(f, res))
    assertEquals("Protection off", HEAT.summary(f.copy(throttleOff = true), res))
    assertEquals("2 on", STANDBY.summary(f, res))
    assertEquals("3 on", STANDBY.summary(f, res, sleeps = true))
    assertEquals("120 Hz", DISPLAY.summary(f, res))
    assertEquals("Standard", NETWORK.summary(f, res))
    assertEquals("2 apps", APP_MODES.summary(f, res))
    assertEquals("3 picked", REMOVE_APPS.summary(f, res))
  }

  @Test fun summariesWithNothingOn() {
    val f = TuningSettings()
    assertEquals("No limit", CHARGING.summary(f, res))
    assertEquals("Off", STANDBY.summary(f, res))
    assertEquals("Standard", DISPLAY.summary(f, res))
    assertEquals("0 apps", APP_MODES.summary(f, res))
    assertEquals("None", REMOVE_APPS.summary(f, res))
  }

  @Test fun aBypassAloneIsShown() =
    assertEquals("Resting", CHARGING.summary(TuningSettings(charging = ChargingSettings(chargeBypass = true)), res))

  @Test fun withoutRootThePageSaysWhyAndAnAlarmStandsIn() {
    page(CHARGING, Fixtures.tune.copy(mode = AccessMode.NONE))
    compose.onNodeWithText("Needs root").assertIsDisplayed()
    compose.onNodeWithText("80%").assertIsNotEnabled()
    compose.onNodeWithText("rest the battery").assertIsNotEnabled()
    compose.onNodeWithText("Tell me at", substring = true).performClick()
    assertTrue(tune.alerts.notifyLevel && tune.alerts.monitorEnabled)
  }

  @Test fun standbyPutsAppsToSleepAndListsThem() {
    page(STANDBY)
    compose.onNodeWithText("Put them to sleep for me").performScrollTo().performClick()
    assertEquals(false, tune.appSleep)
    compose.onNodeWithText("asking me").performScrollTo().performClick()
    compose.onNodeWithText("2 apps").performClick()
    assertEquals(listOf<Route>(Route.SleepingApps, Route.SleepingApps), opened)
    compose.onNodeWithText("Usage access needed", substring = true).assertDoesNotExist()
  }

  @Test fun sleepNeedsToKnowWhatIsOpened() {
    page(STANDBY, Fixtures.tune.copy(usageAccess = false))
    compose.onNodeWithText("Usage access needed", substring = true).assertExists()
  }

  @Test fun gpuLockWarnsBeforeAndAfter() {
    var state by mutableStateOf(Fixtures.tune)
    show { FeatureContent(HEAT, state, null, tune, {}, {}) }
    compose.onNodeWithText("A low battery may shut the phone down.", substring = true).assertExists()
    compose.onNodeWithText("GPU lock is on", substring = true).assertDoesNotExist()
    state = state.copy(features = state.features.copy(gpuLock = true))
    compose.onNodeWithText("GPU lock is on", substring = true).assertExists()
  }

  @Test fun heatGuardOnTheHeatPageEditsSmartSwitching() {
    page(HEAT)
    compose.onNodeWithText("42 °C").performClick()
    // The menu covers the page, where charging pauses at the same number.
    compose.onNodeWithText("45 °C").performClick()
    assertEquals(45, tune.smart.thermalLimit)
  }

  @Test fun heatGuardNeedsSmartSwitching() {
    page(HEAT, Fixtures.tune.copy(auto = Fixtures.tune.auto.copy(enabled = false)))
    compose.onNodeWithText("42 °C").assertIsNotEnabled()
    compose.onNodeWithText("Turn on Automatic", substring = true).assertExists()
  }

  @Test fun reapplySwitchesIsInCleanUp() {
    page(MAINTENANCE)
    compose.onNodeWithText("Reapply switches").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.Feature), tune.commands)
  }

  /** Game modes came with Android 12. */
  @Test @Config(sdk = [30])
  fun perAppModesSayThatTheyNeedAndroid12() {
    var features by mutableStateOf(TuningSettings())
    show { TuneContent(Fixtures.tune.copy(features = features)) { opened += it } }
    compose.onNodeWithText("App modes").assertExists()
    compose.onNodeWithText("Needs Android 12").assertExists()
    // Apps chosen before the update must stay reachable.
    features = TuningSettings(heavyApps = setOf("com.game"))
    compose.onNodeWithText("Needs Android 12").assertDoesNotExist()
    compose.onNodeWithText("Clean up").performClick()
    assertEquals(listOf<Route>(Route.Feature(MAINTENANCE.name)), opened)
  }

  @Test fun aGameWithoutPerformanceModeOffersALowerResolution() {
    val modes = mapOf(
      "com.game.one" to AppMode(ModeState.UNSUPPORTED, canLower = true),
      "com.game.two" to AppMode(ModeState.NOT_A_GAME),
    )
    page(APP_MODES, Fixtures.tune.copy(appModes = modes))
    compose.onNodeWithText("This app has no performance mode").assertExists()
    compose.onNodeWithText("Android doesn't count this app as a game, so it has no modes").assertExists()
    // Only the game that can have it.
    compose.onNodeWithText("Lower resolution").performScrollTo().performClick()
    assertEquals(setOf("com.game.one"), tune.features.scaledApps)
    compose.onNodeWithText("Gaming mode while a game is open").performScrollTo().performClick()
    assertEquals(listOf<Route>(Route.AppRules), opened)
  }

  @Test fun theModesAreAskedForOnceTheChosenAppsAreRead() {
    var state by mutableStateOf(TuneUiState(mode = AccessMode.ROOT))
    show { FeatureContent(APP_MODES, state, Fixtures.apps, tune, {}, {}) }
    compose.waitForIdle()
    assertEquals(0, tune.modesAsked)
    state = Fixtures.tune
    compose.waitForIdle()
    assertEquals(1, tune.modesAsked)
  }

  @Test fun gamingWhileAGameIsOpenNeedsRoot() {
    page(APP_MODES, Fixtures.tune.copy(mode = AccessMode.SHIZUKU))
    compose.onNodeWithText("Gaming mode while a game is open").assertIsNotEnabled()
    compose.onNodeWithText("Needs root").assertExists()
  }

  @Test fun lowMemoryWorksThroughShizuku() {
    page(MAINTENANCE, Fixtures.tune.copy(mode = AccessMode.SHIZUKU))
    compose.onNodeWithText("When memory runs low").performClick()
    compose.onNodeWithText("Keep more apps open").performClick()
    assertEquals("keep", tune.features.lowMemory)
  }

  /** Android 12L brought the controls for it. */
  @Test @Config(sdk = [31]) fun lowMemorySaysThatItNeedsAndroid12L() {
    page(MAINTENANCE)
    compose.onNodeWithText("When memory runs low").assertIsNotEnabled()
    compose.onNodeWithText("Needs Android 12L").assertExists()
  }

  @Test @Config(sdk = [30]) fun miscTweaksStayBeforeAndroid12() {
    page(MAINTENANCE)
    compose.onNodeWithText("Run misc tweaks").assertExists()
  }

  /** The app list is gone after Android ended the app: Save would then store an empty choice. */
  @Test fun aRestoredPageDoesNotReopenTheAppPicker() {
    val restoring = androidx.compose.ui.test.junit4.StateRestorationTester(compose)
    restoring.setContent {
      com.c0d3h01.androidtweaker.ui.theme.AppTheme(com.c0d3h01.androidtweaker.domain.settings.AppSettings()) {
        FeatureContent(REMOVE_APPS, Fixtures.tune, Fixtures.apps, RecordingTune(), {}, {})
      }
    }
    compose.onNodeWithText("Choose apps to remove").performClick()
    compose.onNodeWithText("Save, 3 selected").assertExists()
    restoring.emulateSavedInstanceStateRestore()
    compose.onNodeWithText("Save, 3 selected").assertDoesNotExist()
  }
}
