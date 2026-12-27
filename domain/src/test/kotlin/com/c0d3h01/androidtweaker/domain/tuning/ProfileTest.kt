package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.*
import com.c0d3h01.androidtweaker.domain.battery.*
import com.c0d3h01.androidtweaker.domain.battery.analysis.*
import com.c0d3h01.androidtweaker.domain.battery.monitor.*
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.engine.*
import com.c0d3h01.androidtweaker.domain.tuning.*
import org.junit.Assert.*
import org.junit.Test


class ProfileTest {
  @Test
  fun mapsAll() {
    assertEquals(Profile.BATTERY, Profile.fromCode(1))
    assertEquals(Profile.BALANCED, Profile.fromCode(2))
    assertNull(Profile.fromCode(3))
    assertEquals(Profile.PERFORMANCE, Profile.fromCode(4))
    assertEquals(Profile.GAMING, Profile.fromCode(5))
    assertEquals(4, Profile.entries.size)
    assertEquals("gaming", Profile.PERFORMANCE.preferenceKey)
    assertEquals("performance", Profile.PERFORMANCE.commandKey)
  }

  @Test
  fun interruptedBootApplyBlocksAnotherBootUntilProfileIsConfirmed() {
    val selection = ProfileSelection(reapplyOnBoot = true).confirmed(Profile.BALANCED, AccessMode.ROOT)
    assertTrue(selection.canReapply(Profile.BALANCED.code))
    val interrupted = selection.copy(bootApplyPending = true)
    assertFalse(interrupted.canReapply(Profile.BALANCED.code))
    assertTrue(interrupted.reapplyOnBoot)
    assertTrue(interrupted.confirmed(Profile.BALANCED, AccessMode.ROOT).canReapply(Profile.BALANCED.code))
  }

  @Test
  fun unknownIsNull() {
    assertNull(Profile.fromCode(0))
    assertNull(Profile.fromCode(6))
    assertNull(Profile.fromCode(9))
    assertNull(Profile.fromCode(null))
  }
}
