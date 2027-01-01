package com.c0d3h01.androidtweaker.domain.battery.meter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SteadyDrainTest {
  private val drain = SteadyDrain()

  /** Reads every two seconds from [from] to [to], in seconds. */
  private fun read(from: Int, to: Int, perHour: Float): Float =
    (from..to step 2).map { drain.add(it * 1_000L, perHour, plugged = false)!! }.last()

  @Test
  fun aShortPeakHardlyMovesIt() {
    read(0, 300, 12f)
    assertEquals(12f, read(302, 312, 24f), 0.6f)
  }

  @Test
  fun aLastingChangeGetsThrough() {
    read(0, 300, 12f)
    assertEquals(24f, read(302, 3_000, 24f), 0.5f)
  }

  @Test
  fun itStaysWhileTheMeterCannotTell() {
    read(0, 60, 12f)
    assertEquals(12f, drain.add(62_000, null, plugged = false)!!, 0.01f)
  }

  @Test
  fun aChargeOrALongPauseStartsOver() {
    read(0, 300, 12f)
    assertNull(drain.add(302_000, null, plugged = true))
    assertEquals(24f, drain.add(304_000, 24f, plugged = false)!!, 0.01f)
    assertEquals(6f, drain.add(304_000 + 31 * 60_000L, 6f, plugged = false)!!, 0.01f)
  }
}
