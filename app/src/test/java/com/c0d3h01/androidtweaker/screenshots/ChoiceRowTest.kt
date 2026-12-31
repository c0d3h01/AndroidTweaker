package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.ui.components.rows.ChoiceRow
import org.junit.Assert.assertEquals
import org.junit.Test

class ChoiceRowTest : UiTest() {
  private val picked = mutableListOf<Int>()

  private fun chargeLimit(selected: Int, enabled: Boolean = true) = show {
    ChoiceRow(
      "Charge limit", ChargingSettings.LIMIT_OPTIONS, selected, { if (it == 0) "Off" else "$it%" }, { picked += it },
      description = "Resumes 2% lower", enabled = enabled,
    )
  }

  @Test fun pickingAValueSavesItAndClosesTheSheet() {
    chargeLimit(80)
    compose.onNodeWithText("Charge limit").performClick()
    compose.onNodeWithText("90%").performClick()
    compose.waitForIdle()
    assertEquals(listOf(90), picked)
    compose.onNodeWithText("60%").assertDoesNotExist()
  }

  @Test fun aSavedValueOutsideTheListIsShownAndOffered() {
    chargeLimit(85)
    compose.onNodeWithText("85%", useUnmergedTree = true).assertIsDisplayed()
    compose.onNodeWithText("Charge limit").performClick()
    compose.onNode(hasText("85%") and isSelected()).assertExists()
  }

  @Test fun aDisabledRowDoesNotOpen() {
    chargeLimit(80, enabled = false)
    compose.onNodeWithText("Charge limit").assertIsNotEnabled()
  }
}
