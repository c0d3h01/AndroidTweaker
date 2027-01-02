package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.domain.tuning.AppRule
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRuleContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.AppRulesContent
import com.c0d3h01.androidtweaker.feature.tune.automatic.SmartContent
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartSwitchingTest : UiTest() {
  private val tune = RecordingTune()
  private val opened = mutableListOf<Route>()

  private fun rules(auto: AutoProfileSettings = Fixtures.tune.auto, smart: SmartStatus = Fixtures.tune.smart) {
    tune.smart = auto
    show { SmartContent(Fixtures.tune.copy(auto = auto, smart = smart), tune, {}) { opened += it } }
  }

  @Test fun rulesStandInTheOrderTheyWin() {
    rules()
    val tops = listOf("Above", "Below", "have their own mode.", "From", "While charging, use", "If it won’t last until", "In other apps, use", "Otherwise, keep Performance.")
      .map { bounds(compose.onNodeWithContentDescription(it)).top }
    assertEquals(tops.sorted(), tops)
    assertEquals(tops.distinct(), tops)
  }

  @Test fun theSwitchTurnsItOff() {
    rules()
    compose.onNodeWithText("Switch modes for me").performClick()
    assertEquals(Fixtures.tune.auto.copy(enabled = false), tune.smart)
  }

  @Test fun aCustomNightWindowSurvives() {
    rules(Fixtures.tune.auto.copy(night = true, nightStart = 21 * 60 + 30, nightEnd = 6 * 60))
    compose.onNodeWithText("21:30 to 6:00").assertIsDisplayed()
  }

  @Test fun turningNightOffKeepsTheOtherRules() {
    val before = Fixtures.tune.auto.copy(night = true, nightStart = 23 * 60, nightEnd = 7 * 60)
    rules(before)
    compose.onNodeWithText("11 to 7").performClick()
    compose.onNodeWithText("No hours").performClick()
    assertEquals(before.copy(night = false), tune.smart)
  }

  @Test fun appRulesOpenAsAPage() {
    rules()
    compose.onNodeWithText("3 apps").performClick()
    assertEquals(listOf<Route>(Route.AppRules), opened)
  }

  @Test fun detectionIsAChoice() {
    val before = Fixtures.tune.auto.copy(detect = false, chargingProfile = Profile.BALANCED.code)
    rules(before)
    compose.onNodeWithText("my mode").performClick()
    compose.onNodeWithText("what fits them").performClick()
    assertEquals(before.copy(detect = true), tune.smart)
  }

  @Test fun theBatteryCanBeMadeToLastUntilATime() {
    val before = Fixtures.tune.auto.copy(lastsUntil = 22 * 60)
    rules(before)
    compose.onNodeWithText("10 PM").performClick()
    compose.onNodeWithText("midnight").performClick()
    assertEquals(before.copy(lastsUntil = 0), tune.smart)
  }

  @Test fun appsSayWhatWasFoundUnlessTheyHaveARule() {
    val found = Fixtures.tune.detected + ("com.game.one" to Fixtures.tune.detected.getValue("com.camera"))
    show { AppRulesContent(Fixtures.tune.auto.apps - "com.reader", Fixtures.apps, { null }, {}, found) {} }
    compose.onAllNodesWithText("Performance, works the phone hard").assertCountEquals(1)
    compose.onNodeWithText("Not measured yet").assertIsDisplayed()
  }

  @Test fun missingUsageAccessCanBeGranted() {
    rules(smart = SmartStatus(active = true, usageAccess = false))
    compose.onNodeWithText("Grant").assertIsDisplayed()
  }

  @Test fun everyAppHasAPageOfItsOwn() {
    val names = mutableListOf<String>()
    show { AppRulesContent(emptyMap(), Fixtures.apps, { null }, { names += it }) {} }
    compose.onNodeWithText("Camera").performClick()
    assertEquals(listOf("com.camera"), names)
  }

  @Test fun anAppRuleIsSavedAtOnce() {
    val saved = mutableListOf<AppRule>()
    show { AppRuleContent("com.camera", "Camera", null, { null }, { saved += it }) {} }
    compose.onNodeWithText("Refresh rate").performClick()
    compose.onNodeWithText("60 Hz").performClick()
    assertEquals(listOf(AppRule(refreshHz = 60)), saved)
  }
}
