package com.c0d3h01.androidtweaker.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KernelFilesTest {
  @Test
  fun coresKeepTheirOrderAndMissingFilesAreUnknown() {
    val cores = coresFrom(
      mapOf(
        "$CPU_ROOT/cpu10/online" to "0",
        "$CPU_ROOT/cpu2/cpufreq/cpuinfo_cur_freq" to "1200000",
        "$CPU_ROOT/cpu2/cpufreq/cpuinfo_max_freq" to "2400000",
        "$CPU_ROOT/cpu2/cpufreq/scaling_governor" to "walt",
      ),
    )
    assertEquals(CoreSample(2, true, 1_200_000, null, 2_400_000, "walt"), cores[0])
    assertEquals(CoreSample(10, false, null, null, null, null), cores[1])
  }

  @Test
  fun zonesNeedATypeAndATemperature() {
    val values = mapOf("$THERMAL_ROOT/thermal_zone0/type" to "gpu", "$THERMAL_ROOT/thermal_zone0/temp" to "41500", "$THERMAL_ROOT/thermal_zone1/type" to "soc")
    assertEquals(listOf(ThermalZone("GPU", 41.5f)), thermalFrom(values) { it / 1000f })
  }

  @Test
  fun gpuPrefersTheDevfreqClockAndReadsBusyPairs() {
    val gpu = gpuFrom("/sys/class/kgsl/kgsl-3d0", mapOf("devfreq/cur_freq" to "500000000", "gpu_clock" to "1", "gpubusy" to "25 100"), { null })
    assertEquals(500_000_000L, gpu.curHz)
    assertEquals(25, gpu.busyPercent)
    assertEquals("Adreno", gpu.model)
    assertNull(gpu.tempC)
  }

  /** `userspace` needs a program that sets every speed, and stays at one speed without it. */
  @Test fun governorsOfAllClustersAreListedOnce() {
    assertEquals(listOf("walt", "schedutil", "performance"), governorsFrom(listOf("walt schedutil userspace", "schedutil performance ")))
    assertEquals(emptyList<String>(), governorsFrom(emptyList()))
  }
}
