package com.c0d3h01.androidtweaker.domain.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class KernelFilesTest {
  @Test
  fun readableFilesComeBackByPathAndTheOthersAreLeftOut() {
    val root = Files.createTempDirectory("kernel").toFile()
    try {
      root.resolve("cpu1/cpufreq").mkdirs()
      root.resolve("cpu1/cpufreq/scaling_governor").writeText("schedutil\n")
      root.resolve("cpu0").mkdirs()
      root.resolve("cpu0/online").writeText(" 1\nmore\n")
      root.resolve("cpuidle").mkdirs()
      root.resolve("cpuidle/online").writeText("1\n")
      val values = KernelFiles.read(listOf("$root/cpu[0-9]*"), listOf("online", "cpufreq/scaling_governor"))
      assertEquals(listOf("$root/cpu0/online" to "1", "$root/cpu1/cpufreq/scaling_governor" to "schedutil"), values.toList())
      assertEquals(emptyMap<String, String>(), KernelFiles.read(listOf("$root/missing"), listOf("online")))
    } finally {
      root.deleteRecursively()
    }
  }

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
