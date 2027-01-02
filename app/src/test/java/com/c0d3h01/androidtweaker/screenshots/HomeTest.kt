package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.home.HomeUiState
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class HomeTest : UiTest() {
  private val opened = mutableListOf<Route>()
  private val actions = RecordingHome()

  private val quiet = Fixtures.home.copy(smart = SmartStatus())
  private fun home(state: HomeUiState = quiet) = show { HomeContent(state, { opened += it }, actions) }

  /** The button of a profile; the name of the one that runs is also a title. */
  private fun profile(name: String) = compose.onNode(hasText(name) and isSelectable())

  @Test fun homeShowsTheProfileThatRunsAndWhy() {
    home(quiet.copy(
      selection = Fixtures.selection.copy(code = Profile.BATTERY.code),
      smart = SmartStatus(active = true, profile = Profile.GAMING, reason = AutoReason.APP),
    ))
    profile("Gaming").assertIsSelected()
    profile("Battery").assertIsNotSelected()
    compose.onNodeWithText("Set by Automatic, because of an app rule").assertIsDisplayed()
  }

  @Test fun yourOwnProfileNeedsNoReason() {
    home(quiet.copy(smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.BASE)))
    profile("Performance").assertIsSelected()
    compose.onNodeWithText("Set by Automatic", substring = true).assertDoesNotExist()
  }

  @Test fun aRestartLeavesNoProfileSelected() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED))
    listOf("Battery", "Balanced", "Performance", "Gaming").forEach { profile(it).assertIsNotSelected() }
    compose.onNodeWithText("The restart cleared your mode.", substring = true).assertIsDisplayed()
  }

  @Test fun aRuleThatRunsBeatsNotesAboutYourOwnProfile() {
    var status by mutableStateOf(ProfileStatus.CLEARED)
    show {
      HomeContent(quiet.copy(
        selection = Fixtures.selection.copy(code = Profile.BATTERY.code), profileStatus = status,
        smart = SmartStatus(active = true, profile = Profile.GAMING, reason = AutoReason.APP),
      ), {}, actions)
    }
    listOf(ProfileStatus.CLEARED, ProfileStatus.EDITED).forEach {
      status = it
      profile("Gaming").assertIsSelected()
      compose.onNodeWithText("Set by Automatic, because of an app rule").assertIsDisplayed()
    }
  }

  @Test fun aRuleForYourClearedProfileDidNotBringItBack() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED, smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.APP)))
    profile("Performance").assertIsNotSelected()
    compose.onNodeWithText("The restart cleared your mode.", substring = true).assertIsDisplayed()
  }

  @Test fun aNewChoiceShowsBeforeSmartSwitchingNoticesIt() {
    home(quiet.copy(selection = Fixtures.selection.copy(code = Profile.BALANCED.code), smart = SmartStatus(active = true, profile = Profile.PERFORMANCE)))
    profile("Balanced").assertIsSelected()
  }

  @Test fun aTapAppliesAProfile() {
    home()
    profile("Balanced").performClick()
    assertEquals(listOf(Profile.BALANCED), actions.applied)
  }

  @Test fun aSwipeOnTheFlowerAppliesTheNextProfile() {
    home(quiet.copy(selection = Fixtures.selection.copy(code = Profile.BATTERY.code)))
    compose.onRoot().performTouchInput { swipe(Offset(400f, 250f), Offset(80f, 250f), 400) }
    assertEquals(listOf(Profile.BALANCED), actions.applied)
  }

  @Test fun theSentenceChangesTheLimit() {
    home(quiet.copy(chargeLimit = 80))
    compose.onNodeWithText("80%").performClick()
    compose.onNodeWithText("90%").performClick()
    assertEquals(listOf(90), actions.limits)
  }

  /** Nothing is hidden: what needs root is faded, and a tap on it says so. */
  @Test fun withoutAccessHomeKeepsTheModesAndSaysWhatTheyNeed() {
    val asked = mutableListOf<Need?>()
    show { CompositionLocalProvider(LocalShowAccess provides { asked += it }) { HomeContent(quiet.copy(mode = AccessMode.NONE, cpuUse = null), { opened += it }, actions) } }
    compose.onNodeWithText("Connect", substring = true).assertDoesNotExist()
    compose.onNodeWithText("Needs root").assertIsDisplayed()
    compose.onAllNodes(isSelectable()).assertCountEquals(4)
    listOf("Battery", "Balanced", "Performance", "Gaming").forEach { profile(it).assertIsNotSelected().assertIsNotEnabled() }
    compose.onNodeWithText("Free RAM").assertIsNotEnabled()
    compose.onNodeWithContentDescription("Needs root").performClick()
    assertEquals(listOf<Need?>(Need.ROOT), asked)
    assertTrue(actions.applied.isEmpty() && actions.commands.isEmpty())
    compose.onNodeWithText("CPU speed").assertIsDisplayed()
    listOf("Live overlay", "Widgets", "Battery health", "Battery alerts").forEach { compose.onNodeWithText(it).assertIsDisplayed().performClick() }
    assertEquals(listOf(Route.Live(), Route.Live(widgets = true), Route.Battery(showHealth = true), Route.BatteryAlerts), opened)
  }

  @Test fun shizukuAddsTheActionsItCanRun() {
    home(quiet.copy(mode = AccessMode.SHIZUKU))
    profile("Gaming").assertIsNotEnabled()
    compose.onNodeWithText("Free RAM").assertIsNotEnabled()
    compose.onNodeWithText("Close background apps").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.BackgroundKill), actions.commands)
  }

  @Test fun theLevelOpensTheBatteryPage() {
    home()
    compose.onNodeWithText("76%", substring = true).performClick()
    assertEquals(listOf<Route>(Route.Battery()), opened)
  }

  @Test fun missingReadingsShowDashes() {
    home(quiet.copy(reading = null, snapshot = null))
    assertTrue(compose.onAllNodesWithText("—", substring = true).fetchSemanticsNodes().isNotEmpty())
  }

  @Test fun freeUpMemoryKeepsItsCommand() {
    home()
    compose.onNodeWithText("Free RAM").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.Clean(CleanTarget.RAM)), actions.commands)
  }

  @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi") fun homeFitsOnePhoneScreen() {
    home()
    assertTrue(bounds(text("Battery alerts")).bottom <= 829.dp)
    assertEquals(top("Battery"), top("Gaming"))
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi") fun largeTextNeverCutsAMode() {
    RuntimeEnvironment.setFontScale(2f)
    home(quiet.copy(selection = Fixtures.selection.copy(code = -1)))
    listOf("Battery", "Balanced", "Performance", "Gaming").map(::layoutOf).forEach {
      assertEquals(1, it.lineCount)
      // hasVisualOverflow compares with the width on offer, not with what the name needs.
      assertTrue(it.size.width >= it.multiParagraph.maxIntrinsicWidth)
      assertFalse(it.didOverflowHeight)
    }
    assertTrue(top("Performance") > top("Battery"))
  }

  @Test fun aFreshInstallShowsTheDayToo() {
    show { HomeContent(HomeUiState(reading = Fixtures.reading), {}, RecordingHome()) }
    compose.onNodeWithText("76%").assertExists()
    compose.onNodeWithText("Last 24 hours").assertExists()
    compose.onNodeWithText("Charging").assertExists()
  }
}
