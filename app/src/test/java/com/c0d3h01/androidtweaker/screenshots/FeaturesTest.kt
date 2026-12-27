package com.c0d3h01.androidtweaker.screenshots

import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.*
import com.c0d3h01.androidtweaker.feature.tune.FeatureContent
import com.c0d3h01.androidtweaker.feature.tune.FeaturesPanel
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.summary
import org.junit.Assert.assertEquals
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
    assertEquals("Limit 80%, fuse 45 °C", CHARGING.summary(f, res))
    assertEquals("Throttling on", HEAT.summary(f, res))
    assertEquals("Throttling off, GPU lock on", HEAT.summary(f.copy(throttleOff = true, gpuLock = true), res))
    assertEquals("Force doze, battery saver", STANDBY.summary(f, res))
    assertEquals("120 Hz, native resolution", DISPLAY.summary(f, res))
    assertEquals("Android default", NETWORK.summary(f, res))
    assertEquals("2 in game mode", APP_MODES.summary(f, res))
    assertEquals("3 selected", REMOVE_APPS.summary(f, res))
  }

  @Test fun summariesWithNothingOn() {
    val f = TuningSettings()
    assertEquals("Off", CHARGING.summary(f, res))
    assertEquals("Off", STANDBY.summary(f, res))
    assertEquals("Native resolution", DISPLAY.summary(f, res))
    assertEquals("Off", APP_MODES.summary(f, res))
    assertEquals("None selected", REMOVE_APPS.summary(f, res))
  }

  @Test fun aBypassAloneIsShown() =
    assertEquals("Bypass on", CHARGING.summary(TuningSettings(charging = ChargingSettings(chargeBypass = true)), res))

  @Test fun withoutRootThePageSaysWhyAndNothingChanges() {
    page(CHARGING, Fixtures.tune.copy(mode = AccessMode.NONE))
    compose.onNodeWithText("Connect").assertIsDisplayed()
    compose.onNodeWithText("Charge limit").assertIsNotEnabled()
    compose.onNodeWithText("Charging bypass").assertIsNotEnabled()
  }

  @Test fun gpuLockWarnsBeforeAndAfter() {
    var state by mutableStateOf(Fixtures.tune)
    show { FeatureContent(HEAT, state, null, tune, {}, {}) }
    compose.onNodeWithText("A low battery may shut the phone down.", substring = true).assertExists()
    compose.onNodeWithText("GPU lock is on.", substring = true).assertDoesNotExist()
    state = state.copy(features = state.features.copy(gpuLock = true))
    compose.onNodeWithText("GPU lock is on.", substring = true).assertExists()
  }

  @Test fun heatGuardOnTheHeatPageEditsSmartSwitching() {
    page(HEAT)
    compose.onNodeWithText("Heat guard").performClick()
    compose.onNode(hasText("45 °C") and androidx.compose.ui.test.isSelectable()).performClick()
    assertEquals(45, tune.smart.thermalLimit)
  }

  @Test fun heatGuardNeedsSmartSwitching() {
    page(HEAT, Fixtures.tune.copy(auto = Fixtures.tune.auto.copy(enabled = false)))
    compose.onNodeWithText("Heat guard").assertIsNotEnabled().assertTextContains("Turn on Smart switching first")
  }

  @Test fun reapplySwitchesMovedToMaintenance() {
    page(MAINTENANCE)
    compose.onNodeWithText("Reapply switches").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.Feature), tune.commands)
  }

  /** Game modes came with Android 12. */
  @Test @Config(sdk = [30])
  fun perAppModesAreHiddenBeforeAndroid12() {
    var features by mutableStateOf(TuningSettings())
    show { androidx.compose.foundation.layout.Column { FeaturesPanel(Fixtures.tune.copy(features = features)) { opened += it } } }
    compose.onNodeWithText("App modes").assertDoesNotExist()
    // Apps chosen before the update must stay reachable.
    features = TuningSettings(heavyApps = setOf("com.game"))
    compose.onNodeWithText("App modes").assertExists()
    compose.onNodeWithText("Maintenance").performClick()
    assertEquals(listOf<Route>(Route.Feature(MAINTENANCE.name)), opened)
  }

  @Test fun lowMemoryWorksThroughShizuku() {
    page(MAINTENANCE, Fixtures.tune.copy(mode = AccessMode.SHIZUKU))
    compose.onNodeWithText("When memory runs low").performClick()
    compose.onNodeWithText("Keep more apps open").performClick()
    assertEquals("keep", tune.features.lowMemory)
  }

  /** Android 12L brought the controls for it. */
  @Test @Config(sdk = [31]) fun lowMemoryIsHiddenBeforeAndroid12L() {
    page(MAINTENANCE)
    compose.onNodeWithText("When memory runs low").assertDoesNotExist()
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
        com.c0d3h01.androidtweaker.feature.tune.FeatureContent(com.c0d3h01.androidtweaker.feature.tune.FeatureCategory.REMOVE_APPS, Fixtures.tune, Fixtures.apps, RecordingTune(), {}, {})
      }
    }
    compose.onNodeWithText("Choose apps to remove").performClick()
    compose.onNodeWithText("Save").assertExists()
    restoring.emulateSavedInstanceStateRestore()
    compose.onNodeWithText("Save").assertDoesNotExist()
  }
}
