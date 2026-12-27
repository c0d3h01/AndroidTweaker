package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.home.HomeActions
import com.c0d3h01.androidtweaker.feature.home.HomeContent
import com.c0d3h01.androidtweaker.feature.home.HomeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class HomeTest : UiTest() {
  private val opened = mutableListOf<Route>()
  private val applied = mutableListOf<Profile>()
  private val commands = mutableListOf<EngineCommand>()
  private val actions = object : HomeActions {
    override fun apply(profile: Profile) { applied += profile }
    override fun run(command: EngineCommand) { commands += command }
  }

  private val quiet = Fixtures.home.copy(smart = SmartStatus())
  private fun home(state: HomeUiState = quiet) = show { HomeContent(state, { opened += it }, actions) }

  @Test fun homeShowsTheProfileThatRunsAndWhy() {
    home(quiet.copy(
      selection = Fixtures.selection.copy(code = Profile.BATTERY.code),
      smart = SmartStatus(active = true, profile = Profile.GAMING, reason = AutoReason.APP),
    ))
    compose.onNodeWithText("Gaming").assertIsSelected()
    compose.onNodeWithText("Battery").assertIsNotSelected()
    compose.onNodeWithText("Set by Smart switching, because of an app rule").assertIsDisplayed()
  }

  @Test fun yourOwnProfileNeedsNoReason() {
    home(quiet.copy(smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.BASE)))
    compose.onNodeWithText("Performance").assertIsSelected()
    compose.onNodeWithText("Set by Smart switching", substring = true).assertDoesNotExist()
  }

  @Test fun aRestartLeavesNoProfileSelected() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED))
    listOf("Battery", "Balanced", "Performance", "Gaming").forEach { compose.onNodeWithText(it).assertIsNotSelected() }
    compose.onNodeWithText("The restart cleared your profile.", substring = true).assertIsDisplayed()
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
      compose.onNodeWithText("Gaming").assertIsSelected()
      compose.onNodeWithText("Set by Smart switching, because of an app rule").assertIsDisplayed()
    }
  }

  @Test fun aRuleForYourClearedProfileDidNotBringItBack() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED, smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.APP)))
    compose.onNodeWithText("Performance").assertIsNotSelected()
    compose.onNodeWithText("The restart cleared your profile.", substring = true).assertIsDisplayed()
  }

  @Test fun aNewChoiceShowsBeforeSmartSwitchingNoticesIt() {
    home(quiet.copy(selection = Fixtures.selection.copy(code = Profile.BALANCED.code), smart = SmartStatus(active = true, profile = Profile.PERFORMANCE)))
    compose.onNodeWithText("Balanced").assertIsSelected()
  }

  @Test fun aTapAppliesAProfile() {
    home()
    compose.onNodeWithText("Balanced").performClick()
    assertEquals(listOf(Profile.BALANCED), applied)
  }

  @Test fun editOpensProfiles() {
    home()
    compose.onNodeWithText("Edit").performClick()
    assertEquals(Route.Tune(0), opened.last())
  }

  @Test fun missingReadingsShowDashes() {
    home(quiet.copy(reading = null, snapshot = null))
    compose.onAllNodesWithText("—").onFirst().assertExists()
  }

  @Test fun quickActionsKeepTheirCommands() {
    home()
    compose.onNodeWithText("Doze now").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.DozeNow), commands)
  }

  @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi") fun homeFitsOnePhoneScreen() {
    home()
    assertTrue(bounds(text("Doze now")).bottom <= 780.dp)
    assertEquals(top("CPU speed"), top("Memory"))
  }
}
