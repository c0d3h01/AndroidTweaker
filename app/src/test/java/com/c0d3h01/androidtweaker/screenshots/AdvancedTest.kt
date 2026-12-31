package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.advanced.AdvancedContent
import com.c0d3h01.androidtweaker.feature.tune.advanced.GroupsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedTest : UiTest() {
  private val tune = RecordingTune()
  private val opened = mutableListOf<Route>()
  private fun advanced(state: TuneUiState = Fixtures.tune) = show { AdvancedContent(state, tune, {}) { opened += it } }

  @Test fun choosingAModeOnlyShowsIt() {
    advanced()
    compose.onNodeWithText("Mode to adjust").performClick()
    compose.onNodeWithText("Gaming").performClick()
    compose.onNodeWithText("Apply Gaming").assertIsDisplayed()
    assertTrue(tune.applied.isEmpty())
    compose.onNodeWithText("Apply Gaming").performClick()
    assertEquals(listOf(Profile.GAMING), tune.applied)
  }

  @Test fun theModeThatRunsNeedsNoButton() {
    advanced()
    compose.onNodeWithText("Apply Performance").assertDoesNotExist()
  }

  @Test fun aGovernorOfThisPhoneCanBePicked() {
    advanced()
    compose.onNodeWithText("CPU governor").performScrollTo().performClick()
    compose.onNodeWithText("schedutil").performClick()
    assertEquals("schedutil", tune.profile.governor)
  }

  @Test fun withoutAListOfGovernorsThereIsNothingToPick() {
    advanced(Fixtures.tune.copy(governors = emptyList()))
    compose.onNodeWithText("CPU governor").assertIsNotEnabled()
  }

  @Test fun whatItChangesOpensAPage() {
    advanced()
    compose.onNodeWithText("What it changes").performScrollTo().performClick()
    assertEquals(listOf<Route>(Route.Groups(Profile.PERFORMANCE.code)), opened)
  }

  @Test fun groupsPageTurnsOneGroupOff() {
    show { GroupsContent(Profile.PERFORMANCE, Fixtures.tune, tune) {} }
    compose.onNodeWithText("Storage I/O").performClick()
    assertFalse(tune.profile.has(ProfileGroup.IO))
    assertTrue(tune.profile.has(ProfileGroup.CPU))
  }
}
