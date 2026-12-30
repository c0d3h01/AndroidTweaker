package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.access.*
import com.c0d3h01.androidtweaker.domain.battery.*
import com.c0d3h01.androidtweaker.domain.battery.analysis.*
import com.c0d3h01.androidtweaker.domain.battery.monitor.*
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.engine.*
import com.c0d3h01.androidtweaker.domain.tuning.*
import org.junit.Assert.*
import org.junit.Test


class BatteryUnitsTest {
  @Test fun missingValuesGiveNoPower() {
    assertNull(batteryPowerWatts(null, 4000))
    assertNull(batteryPowerWatts(-500, 0))
    assertEquals(2f, batteryPowerWatts(-500, 4000)!!, 0.001f)
  }

  @Test fun zeroVoltageDoesNotHideTheSecondSupply() {
    assertEquals(4000, resolveBatteryVoltageMv(0, listOf(0, 4_000_000)))
    assertEquals(3900, resolveBatteryVoltageMv(3900, listOf(4_000_000)))
    assertNull(resolveBatteryVoltageMv(0, listOf(0)))
  }

  @Test fun smallNonzeroPowerDoesNotRoundToZero() {
    assertEquals("0.04", formatPowerValue(0.04f))
    assertEquals("0.004", formatPowerValue(0.004f))
    assertEquals("1.5", formatPowerValue(1.5f))
  }
}
