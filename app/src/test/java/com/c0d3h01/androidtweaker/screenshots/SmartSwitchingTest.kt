package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.domain.tuning.AppRule
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.tune.AppRulesContent
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartSwitchingTest : UiTest() {
  private val tune = RecordingTune()
  private val opened = mutableListOf<Route>()

  private fun rules(auto: AutoProfileSettings = Fixtures.tune.auto, smart: SmartStatus = Fixtures.tune.smart) {
    tune.smart = auto
    show { TuneContent(Fixtures.tune.copy(auto = auto, smart = smart), 2, tune) { opened += it } }
  }

  @Test fun rulesStandInTheOrderTheyWin() {
    rules()
    val tops = listOf("Heat guard", "Low battery", "App rules", "Night hours", "While charging", "Otherwise").map(::top)
    assertEquals(tops.sorted(), tops)
  }

  @Test fun itSaysWhatRunsAndWhy() {
    rules()
    compose.onNodeWithText("Now Performance, because of an app rule").assertIsDisplayed()
  }

  @Test fun itSaysWhenNoRuleMatches() {
    rules(smart = SmartStatus(active = true, profile = Profile.BALANCED, reason = AutoReason.BASE))
    compose.onNodeWithText("Now Balanced, your own").assertIsDisplayed()
  }

  @Test fun aCustomNightWindowSurvives() {
    rules(Fixtures.tune.auto.copy(night = true, nightStart = 21 * 60 + 30, nightEnd = 6 * 60))
    compose.onNodeWithText("21:30 to 6:00").assertIsDisplayed()
  }

  @Test fun turningNightOffKeepsTheOtherRules() {
    val before = Fixtures.tune.auto.copy(night = true)
    rules(before)
    compose.onNodeWithText("Night hours").performClick()
    compose.onNode(hasText("Off") and isSelectable()).performClick()
    assertEquals(before.copy(night = false), tune.smart)
  }

  @Test fun appRulesOpenAsAPage() {
    rules()
    compose.onNodeWithText("App rules").performClick()
    assertEquals(listOf<Route>(Route.AppRules), opened)
  }

  @Test fun missingUsageAccessCanBeGranted() {
    rules(smart = SmartStatus(active = true, usageAccess = false))
    compose.onNodeWithText("Grant").assertIsDisplayed()
  }

  @Test fun anAppRuleIsSavedAtOnce() {
    val saved = mutableMapOf<String, AppRule>()
    show { AppRulesContent(emptyMap(), Fixtures.apps, { null }, { name, rule -> saved[name] = rule }, onBack = {}) }
    compose.onNodeWithText("Camera").performClick()
    compose.onNodeWithText("Refresh rate").performClick()
    compose.onNode(hasText("60 Hz") and isSelectable()).performClick()
    assertEquals(mapOf("com.camera" to AppRule(refreshHz = 60)), saved)
  }
}
