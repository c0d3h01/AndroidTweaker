package com.c0d3h01.androidtweaker.ui

import com.c0d3h01.androidtweaker.ui.components.litTicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TickBarTest {
  @Test fun ticksFollowTheRange() {
    assertEquals(0..37, litTicks(0f, 0.76f))
    assertEquals(15..49, litTicks(0.3f, 1f))
    assertTrue(litTicks(0f, 0f).isEmpty())
    assertEquals(0..49, litTicks(-1f, 2f))
  }

  @Test fun aFixedSpeedLightsEverythingUpToIt() = assertEquals(0..49, litTicks(1f, 1f))
}
