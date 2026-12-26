package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.battery.analysis.OvernightDrain
import com.c0d3h01.androidtweaker.domain.battery.analysis.drainRate
import com.c0d3h01.androidtweaker.domain.battery.analysis.overnightDrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrainEstimatorTest {
  private val minute = 60_000L
  private val hour = 60 * minute
  private val now = 100 * hour

  private fun sample(ago: Long, level: Int, screenOn: Boolean, charging: Boolean = false) =
    BatterySample(now - ago, level, null, null, null, charging, screenOn)

  /** One sample a minute from [from] to [to] ago, falling evenly by [drop] percent. */
  private fun stretch(from: Long, to: Long, level: Int, drop: Int, screenOn: Boolean, charging: Boolean = false): List<BatterySample> {
    val steps = ((from - to) / minute).toInt()
    return (0 until steps).map { sample(from - it * minute, level - drop * it / steps, screenOn, charging) }
  }

  @Test
  fun eachScreenStateCountsOnlyItsOwnTime() {
    // 30 min on at 20 %/h, 2 h off at 1 %/h, 30 min on at 20 %/h.
    val samples = stretch(3 * hour, 150 * minute, 90, 10, true) + stretch(150 * minute, 30 * minute, 80, 2, false) +
      stretch(30 * minute, 0, 78, 10, true) + sample(0, 68, true)
    assertEquals(20f, drainRate(samples, screenOn = true, now)!!, 0.5f)
    assertEquals(1f, drainRate(samples, screenOn = false, now)!!, 0.1f)
  }

  @Test
  fun chargingInBetweenDoesNotCount() {
    val samples = stretch(3 * hour, 2 * hour, 50, 10, true) + stretch(2 * hour, 1 * hour, 40, -40, true, charging = true) +
      stretch(1 * hour, 0, 80, 10, true) + sample(0, 70, true)
    assertEquals(10f, drainRate(samples, screenOn = true, now)!!, 0.5f)
  }

  @Test
  fun timeNobodyWatchedDoesNotCount() {
    val samples = stretch(5 * hour, 4 * hour, 90, 10, true) + stretch(1 * hour, 0, 60, 10, true) + sample(0, 50, true)
    assertEquals(10f, drainRate(samples, screenOn = true, now)!!, 0.5f)
  }

  @Test
  fun aFewMinutesAreTooLittle() {
    assertNull(drainRate(stretch(5 * minute, 0, 50, 1, true), screenOn = true, now))
    assertNull(drainRate(emptyList(), screenOn = false, now))
  }

  @Test
  fun aTopUpInTheNightKeepsTheLongestStretch() {
    val samples = stretch(8 * hour, 7 * hour, 60, 2, false) + stretch(7 * hour, 6 * hour, 58, -32, false, charging = true) +
      stretch(6 * hour, 1 * hour, 90, 5, false) + sample(1 * hour, 85, false)
    assertEquals(OvernightDrain(90, 85, 5 * hour), overnightDrain(samples, now))
  }
}
