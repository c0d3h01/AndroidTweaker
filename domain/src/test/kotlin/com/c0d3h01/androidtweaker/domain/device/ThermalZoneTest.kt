package com.c0d3h01.androidtweaker.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThermalZoneTest {
  @Test fun numberedZonesCountAsTheirChip() {
    val zones = rankThermalZones(listOf("cpu-0-0-usr" to 46f, "cpu-1-1-usr" to 51f, "gpuss-0" to 44f))
    assertEquals(51f, zones.hottest("CPU"))
    assertEquals(44f, zones.hottest("GPU"))
    assertNull(zones.hottest("Battery"))
  }
}
