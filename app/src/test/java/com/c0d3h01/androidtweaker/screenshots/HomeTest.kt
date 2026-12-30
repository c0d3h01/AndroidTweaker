package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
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

  /** The button of a profile; the name of the one that runs is also a title. */
  private fun profile(name: String) = compose.onNode(hasText(name) and isSelectable())

  @Test fun homeShowsTheProfileThatRunsAndWhy() {
    home(quiet.copy(
      selection = Fixtures.selection.copy(code = Profile.BATTERY.code),
      smart = SmartStatus(active = true, profile = Profile.GAMING, reason = AutoReason.APP),
    ))
    profile("Gaming").assertIsSelected()
    profile("Battery").assertIsNotSelected()
    compose.onNodeWithText("Set by Smart switching, because of an app rule").assertIsDisplayed()
  }

  @Test fun yourOwnProfileNeedsNoReason() {
    home(quiet.copy(smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.BASE)))
    profile("Performance").assertIsSelected()
    compose.onNodeWithText("Set by Smart switching", substring = true).assertDoesNotExist()
  }

  @Test fun aRestartLeavesNoProfileSelected() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED))
    listOf("Battery", "Balanced", "Performance", "Gaming").forEach { profile(it).assertIsNotSelected() }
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
      profile("Gaming").assertIsSelected()
      compose.onNodeWithText("Set by Smart switching, because of an app rule").assertIsDisplayed()
    }
  }

  @Test fun aRuleForYourClearedProfileDidNotBringItBack() {
    home(quiet.copy(profileStatus = ProfileStatus.CLEARED, smart = SmartStatus(active = true, profile = Profile.PERFORMANCE, reason = AutoReason.APP)))
    profile("Performance").assertIsNotSelected()
    compose.onNodeWithText("The restart cleared your profile.", substring = true).assertIsDisplayed()
  }

  @Test fun aNewChoiceShowsBeforeSmartSwitchingNoticesIt() {
    home(quiet.copy(selection = Fixtures.selection.copy(code = Profile.BALANCED.code), smart = SmartStatus(active = true, profile = Profile.PERFORMANCE)))
    profile("Balanced").assertIsSelected()
  }

  @Test fun aTapAppliesAProfile() {
    home()
    profile("Balanced").performClick()
    assertEquals(listOf(Profile.BALANCED), applied)
  }

  @Test fun aSwipeOnTheFlowerAppliesTheNextProfile() {
    home(quiet.copy(selection = Fixtures.selection.copy(code = Profile.BATTERY.code)))
    compose.onRoot().performTouchInput { swipe(Offset(centerX + 300f, 900f), Offset(centerX - 200f, 900f), 400) }
    assertEquals(listOf(Profile.BALANCED), applied)
  }

  @Test fun theSentenceOpensWhatItNames() {
    home(quiet.copy(chargeLimit = 80))
    compose.onNodeWithText("80%").performClick()
    compose.onNodeWithText("cool").performClick()
    assertEquals(listOf(Route.Feature("CHARGING"), Route.Monitor), opened)
  }

  @Test fun withoutAccessHomeOffersToConnect() {
    home(quiet.copy(mode = AccessMode.NONE, snapshot = null, reading = null))
    compose.onNodeWithText("Connect").assertIsDisplayed()
    compose.onNodeWithContentDescription("Charging has").assertDoesNotExist()
    compose.onNodeWithText("cool").assertDoesNotExist()
  }

  @Test fun missingReadingsShowDashes() {
    home(quiet.copy(reading = null, snapshot = null))
    compose.onNodeWithText("—", substring = true).assertExists()
  }

  @Test fun freeUpMemoryKeepsItsCommand() {
    home()
    compose.onNodeWithText("Free up memory").performClick()
    assertEquals(listOf<EngineCommand>(EngineCommand.Clean(CleanTarget.RAM)), commands)
  }

  @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi") fun homeFitsOnePhoneScreen() {
    home()
    assertTrue(bounds(text("Free up memory")).bottom <= 800.dp)
    assertEquals(top("Battery"), top("Gaming"))
  }
}
