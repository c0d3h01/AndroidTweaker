package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.usualPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The decisions have tests of their own in `measure/src/sleep.rs`. */
class SleepTest {
  private val now = 2_000_000_000_000L
  private val browser = SleepApp("com.browser", own = true, usedAt = now, days = 1)

  private fun read(mah: Int) = checkNotNull(SleepCounters.parse("capacity 5000\ndrain com.browser $mah 0 0"))

  @Test
  fun aNightOfDrainIsFound() {
    val state = Sleeping(enabled = true).measured(read(10), read(310), now)
    val judged = state.judge(listOf(browser), now).getValue("com.browser")
    assertEquals(6f, judged.percent, 0.01f)
    assertTrue(judged.drains)
    assertEquals(SleepGroup.OTHER, judged.group)
    assertFalse(state.judge(listOf(browser.copy(kept = true)), now).getValue("com.browser").drains)
    assertNull(SleepCounters.parse("Permission Denial"))
  }

  @Test
  fun wakingAnAppKeepsItAwakeUntilItIsPutToSleepAgain() {
    val names = listOf("com.browser")
    val asleep = Sleeping().withAsleep(names) { Sleeper(now) }
    assertEquals(SleepGroup.ASLEEP, asleep.judge(listOf(browser), now).getValue("com.browser").group)
    val woken = asleep.withAwake(names, stay = true)
    assertEquals(setOf("com.browser"), woken.awake)
    assertFalse(woken.active)
    assertEquals(emptySet<String>(), woken.withAsleep(names) { Sleeper(now) }.awake)
  }

  @Test
  fun aUsualDayMixesBothRates() {
    val day = BatterySession(0, 10, false, 90, 20, 0, 3f, 30f, Plugged.NONE, 0, null, 4 * 3_600_000, 12 * 3_600_000, 0)
    assertEquals(3.5f, checkNotNull(usualPace(DrainRates(screenOn = 11f, screenOff = 1f), listOf(day))), 0.01f)
    assertNull(usualPace(DrainRates(screenOn = 11f), listOf(day)))
    assertNull(usualPace(DrainRates(screenOn = 11f, screenOff = 1f), emptyList()))
  }
}
