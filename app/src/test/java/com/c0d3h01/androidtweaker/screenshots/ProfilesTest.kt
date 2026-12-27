package com.c0d3h01.androidtweaker.screenshots

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.feature.tune.GroupsContent
import com.c0d3h01.androidtweaker.feature.tune.TuneContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

class ProfilesTest : UiTest() {
  private val tune = RecordingTune()
  private fun profiles() = show { TuneContent(Fixtures.tune, 0, tune) {} }

  @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi")
  fun profilesShareOneRowOnPhones() {
    profiles()
    assertEquals(top("Battery"), top("Gaming"))
  }

  @Test @Config(qualifiers = "w320dp-h1600dp-xhdpi")
  fun largeTextNeverCutsAProfileOrHidesATab() {
    RuntimeEnvironment.setFontScale(2f)
    profiles()
    listOf("Battery", "Balanced", "Performance", "Gaming").map(::layoutOf).forEach {
      assertEquals(1, it.lineCount)
      // hasVisualOverflow compares with the width on offer, not with what the name needs.
      assertTrue(it.size.width >= it.multiParagraph.maxIntrinsicWidth)
      assertFalse(it.didOverflowHeight)
    }
    assertTrue(top("Performance") > top("Battery"))
    val tab = compose.onNode(hasText("Smart switching") and isSelectable())
    tab.performScrollTo().performClick()
    tab.assertIsSelected()
  }

  @Test fun choosingAProfileOnlyShowsIt() {
    profiles()
    compose.onNodeWithText("Gaming").performClick()
    compose.onNodeWithText("Apply Gaming").assertIsDisplayed()
    assertTrue(tune.applied.isEmpty())
    compose.onNodeWithText("Apply Gaming").performClick()
    assertEquals(listOf(Profile.GAMING), tune.applied)
  }

  @Test fun aGovernorOfThisPhoneCanBePicked() {
    show { TuneContent(Fixtures.tune.copy(governors = listOf("walt", "schedutil")), 0, tune) {} }
    compose.onNodeWithText("CPU governor").performScrollTo().performClick()
    compose.onNodeWithText("schedutil").performClick()
    assertEquals("schedutil", tune.profile.governor)
  }

  @Test fun withoutAListOfGovernorsThereIsNothingToPick() {
    profiles()
    compose.onNodeWithText("CPU governor").assertIsNotEnabled()
  }

  @Test fun groupsPageTurnsOneGroupOff() {
    show { GroupsContent(Profile.PERFORMANCE, Fixtures.tune, tune) {} }
    compose.onNodeWithText("Storage I/O").performClick()
    assertFalse(tune.profile.has(ProfileGroup.IO))
    assertTrue(tune.profile.has(ProfileGroup.CPU))
  }
}
