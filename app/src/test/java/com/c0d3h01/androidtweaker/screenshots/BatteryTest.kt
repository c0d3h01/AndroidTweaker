package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.feature.battery.BatteryActions
import com.c0d3h01.androidtweaker.feature.battery.BatteryContent
import com.c0d3h01.androidtweaker.feature.battery.BatteryUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryTest : UiTest() {
  private var deleted = false
  private var appInfo = 0
  private val actions = object : BatteryActions {
    override fun refreshUsage() = Unit
    override fun openUsageAccess() = Unit
    override fun openAppInfo() { appInfo++ }
    override fun setMonitoring(on: Boolean) = Unit
    override fun update(change: (BatterySettings) -> BatterySettings) = Unit
    override fun deleteHistory() { deleted = true }
    override fun exportCsv(title: String) = Unit
    override fun exportBackup(title: String) = Unit
  }

  private fun battery(state: BatteryUiState = Fixtures.battery, usage: Boolean = false) = show { BatteryContent(state, {}, actions, usage) }
  private fun tab(name: String) = compose.onNode(hasText(name) and isSelectable()).performClick()

  @Test fun liveHoldsLevelNumbersAndMonitor() {
    battery()
    listOf("76%", "1.6\u00A0W", "-412\u00A0mA", "7.8%/h", "0.9%/h", "Background monitor").forEach { compose.onNodeWithText(it).assertExists(it) }
  }

  @Test fun aFirstEstimateIsMarked() {
    battery(Fixtures.battery.copy(drainOnRough = true))
    listOf("≈7.8%/h", "0.9%/h").forEach { compose.onNodeWithText(it).assertExists(it) }
    compose.onNodeWithText("first estimate", substring = true).assertExists()
  }

  @Test fun otherTabsStartWithTheirOwnContent() {
    battery()
    tab("Health")
    compose.onNodeWithText("Background monitor").assertDoesNotExist()
    compose.onNodeWithText("Full capacity").assertExists()
  }

  @Test fun withoutHistoryTheLevelStillShows() {
    battery(Fixtures.battery.copy(samples = emptyList()))
    compose.onNodeWithText("76%").assertExists()
    compose.onNodeWithText("Turn on the background monitor", substring = true).assertExists()
  }

  @Test fun theChargerIsNamedWhileCharging() {
    battery(Fixtures.battery.copy(reading = Fixtures.reading.copy(status = BatteryStatus.CHARGING, plugged = Plugged.AC, currentMa = 2_400)))
    compose.onNodeWithText("Charging, ", substring = true).assertExists()
  }

  @Test fun homeLinksStraightToUsage() {
    battery(usage = true)
    compose.onNodeWithText("Usage access needed").assertExists()
    compose.onNodeWithText("Grant").assertExists()
  }

  @Test fun aGreyedOutSwitchIsExplained() {
    battery(usage = true)
    compose.onNodeWithText("Switch greyed out?").performClick()
    assertEquals(1, appInfo)
  }

  @Test @org.robolectric.annotation.Config(sdk = [32]) fun olderAndroidNeverGreysItOut() {
    battery(usage = true)
    compose.onNodeWithText("Usage access needed").assertExists()
    compose.onNodeWithText("Switch greyed out?").assertDoesNotExist()
  }

  @Test fun historyIsDeletedOnlyAfterAQuestion() {
    battery()
    tab("History")
    compose.onNodeWithText("Delete history").performClick()
    assertTrue(!deleted)
    compose.onNodeWithText("Clear").performClick()
    assertTrue(deleted)
  }
}
