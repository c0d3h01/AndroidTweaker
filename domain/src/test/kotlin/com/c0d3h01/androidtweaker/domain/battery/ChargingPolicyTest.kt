package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.battery.monitor.mayHold
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargingPolicyTest {
  @Test
  fun theEngineIsAskedOnlyNearALimit() {
    val rules = ChargingSettings(chargeLimit = 80, tempFuse = 45)
    assertFalse(rules.mayHold(50, 30f))
    assertTrue(rules.mayHold(79, 30f))
    assertTrue(rules.mayHold(50, 44f))
    assertFalse(ChargingSettings().mayHold(100, 60f))
  }

  @Test
  fun unknownReadingsAndBypassAlwaysCount() {
    assertTrue(ChargingSettings(chargeLimit = 80).mayHold(null, 30f))
    assertTrue(ChargingSettings(tempFuse = 45).mayHold(50, null))
    assertTrue(ChargingSettings(chargeBypass = true).mayHold(10, 20f))
  }
}
