package com.c0d3h01.androidtweaker.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThermalZoneTest {
  @Test fun numberedZonesCountAsTheirChip() {
    val zones = thermalFrom(
      listOf("cpu-0-0-usr" to 46, "cpu-1-1-usr" to 51, "gpuss-0" to 44).flatMapIndexed { index, (type, temp) ->
        listOf("$THERMAL_ROOT/thermal_zone$index/type" to type, "$THERMAL_ROOT/thermal_zone$index/temp" to "${temp}000")
      }.toMap(),
    )
    assertEquals(51f, zones.hottest("CPU"))
    assertEquals(44f, zones.hottest("GPU"))
    assertNull(zones.hottest("Battery"))
  }
}
