package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEvent
import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEventType.HIDDEN
import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEventType.SCREEN_OFF
import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEventType.SHOWN
import com.c0d3h01.androidtweaker.domain.battery.analysis.screenTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenTimeTest {
  @Test
  fun countsOnlyFromTheChargeUntilNow() {
    val events = sequenceOf(ScreenEvent(50, SHOWN, "a", "Main"), ScreenEvent(130, HIDDEN, "a", "Main"), ScreenEvent(130, SHOWN, "b", "Main"))
    assertEquals(mapOf("a" to 30L, "b" to 70L), screenTime(events, since = 100, now = 200))
  }

  @Test
  fun changingScreensInsideAnAppIsOneVisit() {
    val events = sequenceOf(
      ScreenEvent(0, SHOWN, "a", "Main"), ScreenEvent(10, SHOWN, "a", "Detail"), ScreenEvent(11, HIDDEN, "a", "Main"),
      ScreenEvent(40, HIDDEN, "a", "Detail"),
    )
    assertEquals(mapOf("a" to 40L), screenTime(events, since = 0, now = 100))
  }

  @Test
  fun aDarkScreenEndsEveryVisit() {
    val events = sequenceOf(ScreenEvent(0, SHOWN, "a"), ScreenEvent(20, SCREEN_OFF), ScreenEvent(90, HIDDEN, "a"))
    assertEquals(mapOf("a" to 20L), screenTime(events, since = 0, now = 100))
  }
}
