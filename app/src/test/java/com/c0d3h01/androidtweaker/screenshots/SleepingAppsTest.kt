package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepingAppsContent
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepingAppsTest : UiTest() {
  private val sleep = RecordingSleep()

  private fun page() = show { SleepingAppsContent(Fixtures.sleeping, sleep) {} }

  @Test fun everyAppSaysWhyItIsWhereItIs() {
    page()
    listOf(
      "Unused for 21 days", "Used 6% in the background in a day", "You put it to sleep", "You chose this", "A keyboard of yours", "You woke it", "Hardly uses the battery",
    ).forEach { text(it).assertIsDisplayed() }
    val tops = listOf("Ready for deep sleep", "Sleeping", "Always awake", "Other apps").map(::top)
    assertEquals(tops.sorted(), tops)
  }

  @Test fun eachGroupHasItsOwnAction() {
    page()
    listOf("Theme Store", "Browser", "News", "Camera", "Chat", "Keyboard").forEach { compose.onAllNodesWithText(it).onFirst().performClick() }
    // What the phone needs, or the user keeps awake elsewhere, can't be changed here.
    assertEquals(listOf("deep com.themes", "wake com.browser", "sleep com.news", "sleep com.camera"), sleep.asked)
  }

  @Test fun searchFindsAnApp() {
    page()
    compose.onNodeWithText("Search apps").performTextInput("maps")
    compose.onNodeWithText("Maps").assertIsDisplayed()
    compose.onNodeWithText("Browser").assertDoesNotExist()
  }
}
