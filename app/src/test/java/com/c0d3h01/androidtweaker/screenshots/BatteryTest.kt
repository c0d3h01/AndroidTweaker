package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.battery.BatteryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class BatteryTest : UiTest() {
  private var deleted = false
  private var appInfo = 0
  private val actions = object : QuietBattery() {
    override fun openAppInfo() { appInfo++ }
    override fun deleteHistory() { deleted = true }
  }

  private fun battery(state: BatteryUiState = Fixtures.battery, health: Boolean = false) = show { BatteryContent(state, {}, actions, health) }
  private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable()).performClick()

  @Test fun liveHoldsLevelNumbersAndMonitor() {
    battery()
    listOf("76%", "1.6\u00A0W", "-412\u00A0mA", "7.8\u00A0%/h", "0.9\u00A0%/h", "Background monitor").forEach { compose.onNodeWithText(it).assertExists(it) }
  }

  @Test fun aFirstEstimateIsMarked() {
    battery(Fixtures.battery.copy(drainOnRough = true))
    listOf("≈7.8\u00A0%/h", "0.9\u00A0%/h").forEach { compose.onNodeWithText(it).assertExists(it) }
    compose.onNodeWithText("first estimate", substring = true).assertExists()
  }

  @Test fun otherTabsStartWithTheirOwnContent() {
    battery()
    tab("Health")
    compose.onNodeWithText("Background monitor").assertDoesNotExist()
    compose.onNodeWithText("When new").assertExists()
  }

  @Test fun withoutHistoryTheLevelStillShows() {
    val asked = mutableListOf<Boolean>()
    val model = object : QuietBattery() { override fun setMonitoring(on: Boolean) { asked += on } }
    show { BatteryContent(Fixtures.battery.copy(samples = emptyList(), settings = BatterySettings()), {}, model) }
    compose.onNodeWithText("76%").assertExists()
    compose.onNodeWithText("Last 24 hours").assertExists()
    compose.onNodeWithText("Turn on").performClick()
    assertEquals(listOf(true), asked)
  }

  @Test fun theChargerIsNamedWhileCharging() {
    battery(Fixtures.battery.copy(reading = Fixtures.reading.copy(status = BatteryStatus.CHARGING, plugged = Plugged.AC, currentMa = 2_400)))
    compose.onNodeWithText("Charging, ", substring = true).assertExists()
  }

  @Test fun homeLinksStraightToHealth() {
    battery(health = true)
    compose.onNodeWithText("When new").assertExists()
  }

  @Test fun aGreyedOutSwitchIsExplained() {
    battery()
    tab("Usage")
    compose.onNodeWithText("Switch greyed out?").performClick()
    assertEquals(1, appInfo)
  }

  @Test @Config(sdk = [32]) fun olderAndroidNeverGreysItOut() {
    battery()
    tab("Usage")
    compose.onNodeWithText("Allow usage access").assertExists()
    compose.onNodeWithText("Switch greyed out?").assertDoesNotExist()
  }

  @Test fun historyIsDeletedOnlyAfterAQuestion() {
    battery()
    tab("History")
    compose.onNodeWithText("Delete history…").performClick()
    assertTrue(!deleted)
    compose.onNodeWithText("Delete history").performClick()
    // The question leaves first.
    compose.waitForIdle()
    assertTrue(deleted)
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi") fun largeTextHidesNoTab() {
    RuntimeEnvironment.setFontScale(2f)
    battery()
    val last = compose.onNode(hasText("History") and isSelectable())
    last.performScrollTo().performClick()
    last.assertIsSelected()
  }
}
