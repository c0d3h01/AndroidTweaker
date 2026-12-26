package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileStatusTest {
  private val settings = ProfileSettings(cpuCeiling = 90)
  private val chosen = ProfileSelection().confirmed(Profile.BALANCED, AccessMode.ROOT)
  private val selection = chosen.copy(applied = settings, appliedBoot = 7)

  @Test
  fun onlyTheAppliedSettingsInThisBootAreActive() {
    assertEquals(ProfileStatus.ACTIVE, selection.statusOf(Profile.BALANCED, settings, 7))
    assertEquals(ProfileStatus.EDITED, selection.statusOf(Profile.BALANCED, settings.copy(cpuCeiling = 60), 7))
    assertEquals(ProfileStatus.CLEARED, selection.statusOf(Profile.BALANCED, settings, 8))
    assertEquals(ProfileStatus.OFF, selection.statusOf(Profile.BATTERY, settings, 7))
  }

  @Test
  fun anUpdateFromAnOlderVersionKeepsTheProfileActive() {
    assertEquals(ProfileStatus.ACTIVE, chosen.statusOf(Profile.BALANCED, settings, 7))
  }
}
