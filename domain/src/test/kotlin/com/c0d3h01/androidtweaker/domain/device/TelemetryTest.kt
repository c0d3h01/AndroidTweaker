package com.c0d3h01.androidtweaker.domain.device

import com.c0d3h01.androidtweaker.domain.access.*
import com.c0d3h01.androidtweaker.domain.battery.*
import com.c0d3h01.androidtweaker.domain.battery.analysis.*
import com.c0d3h01.androidtweaker.domain.battery.monitor.*
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.engine.*
import com.c0d3h01.androidtweaker.domain.tuning.*
import org.junit.Assert.*
import org.junit.Test
import com.c0d3h01.androidtweaker.domain.logs.*


class TelemetryTest {
  private fun core(
    index: Int,
    min: Long,
    max: Long,
    cur: Long = max / 2,
    online: Boolean = true,
  ) = CoreSample(
    index = index,
    online = online,
    curKHz = cur,
    minKHz = min,
    maxKHz = max,
    governor = "schedutil",
  )

  @Test
  fun coresSplitIntoConsecutiveClusters() {
    val cores =
      listOf(
        core(0, 300_000, 1_800_000),
        core(1, 300_000, 1_800_000),
        core(2, 300_000, 1_800_000),
        core(3, 300_000, 1_800_000),
        core(4, 800_000, 2_400_000),
        core(5, 800_000, 2_400_000),
        core(6, 800_000, 2_400_000),
        core(7, 1_400_000, 2_800_000, cur = 2_800_000),
      )
    val clusters = clusterCores(cores)
    assertEquals(3, clusters.size)
    assertEquals(listOf("LITTLE", "MID", "PRIME"), clusters.map { it.label })
    assertEquals(4, clusters[0].cores.size)
    assertEquals(3, clusters[1].cores.size)
    assertEquals(1, clusters[2].cores.size)
    assertEquals(2_800_000L, clusters[2].curKHz)
    assertEquals(2_800_000L, clusters[2].maxKHz)
  }

  @Test
  fun singleClusterIsLabelledCluster() {
    val clusters = clusterCores(listOf(core(0, 300_000, 1_800_000), core(1, 300_000, 1_800_000)))
    assertEquals(1, clusters.size)
    assertEquals("CLUSTER", clusters[0].label)
  }

  @Test
  fun thermalUnitsNormalise() {
    assertEquals(45f, normalizeTempC(45_000)!!, 0.01f)
    assertEquals(45f, normalizeTempC(450)!!, 0.01f)
    assertEquals(45f, normalizeTempC(45)!!, 0.01f)
    assertNull(normalizeTempC(0))
    assertNull(normalizeTempC(500_000))
  }

  @Test
  fun meminfoParsesKilobytesToBytes() {
    val pair =
      parseMeminfo(
        """
        MemTotal:       8000000 kB
        MemFree:         200000 kB
        MemAvailable:   3000000 kB
        """.trimIndent(),
      )
    assertEquals(8_000_000L * 1024, pair?.first)
    assertEquals(3_000_000L * 1024, pair?.second)
  }

  @Test
  fun thermalNamesAreReadable() {
    assertEquals("CPU 0", friendlyThermalName("cpu-0-0-usr"))
    assertEquals("SoC", friendlyThermalName("soc-thermal"))
    assertEquals("GPU", friendlyThermalName("gpu-thermal"))
    assertEquals("Skin", friendlyThermalName("skin-therm"))
    assertEquals("Battery", friendlyThermalName("battery"))
  }

  @Test
  fun logClassificationUsesSeverityWords() {
    assertEquals(LogLevel.ERROR, classifyLogLine("EXT4-fs: failed to mount"))
    assertEquals(LogLevel.WARN, classifyLogLine("CPU7 throttle event tripped at 78C"))
    assertEquals(LogLevel.OK, classifyLogLine("su request granted to pid 4821"))
    assertEquals(LogLevel.INFO, classifyLogLine("Cluster0 entered C3-deep sleep"))
  }


  @Test
  fun frequencyFormattingIsHumanReadable() {
    assertTrue(formatKHz(2_800_000).contains("GHz"))
    assertTrue(formatKHz(1_800_000).contains("GHz"))
    assertTrue(formatHz(587_000_000).contains("MHz"))
    assertEquals("—", formatKHz(null))
  }

  @Test
  fun unitsStayWithTheirNumbers() {
    assertEquals("2.80\u00A0GHz", formatKHz(2_800_000))
    assertEquals("587\u00A0MHz", formatHz(587_000_000))
    assertEquals("1.5\u00A0GB", formatBytes(1_610_612_736))
  }

  @Test fun cpuCountersExcludeGuestAndTreatIoWaitAsIdle() {
    val first = parseCpuTicks("cpu 10 0 20 60 10 0 0 0 5 0")!!
    val next = parseCpuTicks("cpu 15 0 25 85 15 0 0 0 8 0")!!
    assertEquals(25f, next.usageSince(first)!!, 0.001f)
    assertNull(next.usageSince(next))
    assertNull(first.usageSince(next))
    assertNull(parseCpuTicks("permission denied"))
  }

  @Test fun sensorPercentPreservesDecimalAndRejectsInvalidReadings() {
    assertEquals(43, parseSensorPercent("42.8 %"))
    assertNull(parseSensorPercent("101%"))
    assertNull(parseSensorPercent("-5%"))
    assertNull(parseSensorPercent("20 50"))
  }
  @Test fun batterySensorUsesTenthsEvenBelowRoomTemperature() {
    assertEquals(15.0f, batteryTempFromTenths(150)!!, 0f)
    assertEquals(-2.4f, batteryTempFromTenths(-24)!!, 0f)
    assertNull(batteryTempFromTenths(Int.MIN_VALUE.toLong()))
  }
}
