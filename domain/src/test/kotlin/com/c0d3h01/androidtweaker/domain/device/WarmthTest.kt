package com.c0d3h01.androidtweaker.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WarmthTest {
  @Test fun theWarmerOfBatteryAndCpuDecides() {
    assertEquals(Warmth.COOL, Warmth.of(31f, 47f))
    assertEquals(Warmth.WARM, Warmth.of(39f, 47f))
    assertEquals(Warmth.WARM, Warmth.of(31f, 65f))
    assertEquals(Warmth.HOT, Warmth.of(42f, null))
    assertEquals(Warmth.HOT, Warmth.of(null, 85f))
  }

  @Test fun noReadingIsNotCool() = assertNull(Warmth.of(null, null))
}
