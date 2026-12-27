package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.*
import com.c0d3h01.androidtweaker.domain.battery.*
import com.c0d3h01.androidtweaker.domain.battery.analysis.*
import com.c0d3h01.androidtweaker.domain.battery.monitor.*
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.engine.*
import com.c0d3h01.androidtweaker.domain.tuning.*
import org.junit.Assert.*
import org.junit.Test


class ProfileSettingsTest {
  @Test
  fun defaultsEnableEveryGroupAndOverrideNothing() {
    val conf = ProfileSettings().conf()
    ProfileGroup.entries.forEach { assertTrue(it.key, conf.contains(it.key)) }
    assertFalse(conf.contains("CEILING_PCT="))
    assertFalse(conf.contains("VM_SWAPPINESS="))
    assertFalse(conf.contains("IO_READ_AHEAD="))
  }

  @Test
  fun groupsAreWrittenInEngineOrderAndDisabledOnesDropped() {
    val prefs = ProfileSettings(groups = setOf("vm", "cpu"))
    assertTrue(prefs.conf().contains("TWEAK_GROUPS=\"cpu vm\""))
  }

  @Test
  fun noGroupsWritesAnEmptyListSoNothingApplies() {
    assertTrue(ProfileSettings(groups = emptySet()).conf().contains("TWEAK_GROUPS=\"\""))
  }

  @Test
  fun ceilingsArePassedAsPercentages() {
    val conf = ProfileSettings(cpuCeiling = 75, gpuCeiling = 60).conf()
    assertTrue(conf.contains("CPU_CEILING_PCT=75\n"))
    assertTrue(conf.contains("GPU_CEILING_PCT=60\n"))
    assertFalse(ProfileSettings().conf().contains("CEILING_PCT"))
  }

  @Test
  fun aGovernorIsWrittenOnlyWhenItIsAName() {
    assertTrue(ProfileSettings(governor = "sugov_ext").conf().contains("CPU_GOVERNOR=sugov_ext\n"))
    listOf(null, "", "a b", "x\nTWEAK_GROUPS=", "\$(reboot)").forEach {
      assertFalse("$it", ProfileSettings(governor = it).conf().contains("CPU_GOVERNOR"))
    }
  }

  @Test
  fun everyLineIsAPlainAssignment() {
    val conf = ProfileSettings(governor = "schedutil", cpuCeiling = 75, gpuCeiling = 60, swappiness = 60, readAheadKb = 256).conf(refreshHz = 120)
    assertTrue(conf.contains("APP_FPS=120\n"))
    assertFalse(ProfileSettings().conf().contains("APP_FPS"))
    val line = Regex("""#.*|[A-Z0-9_]+=("[a-z ]*"|[A-Za-z0-9_-]+)""")
    conf.lineSequence().filter { it.isNotEmpty() }.forEach { assertTrue(it, line.matches(it)) }
  }

  @Test
  fun limitsAreClampedBeforeTheyReachTheEngine() {
    val conf = ProfileSettings(cpuCeiling = 5, swappiness = 900, readAheadKb = 1).conf()
    assertTrue(conf.contains("CPU_CEILING_PCT=20\n"))
    assertTrue(conf.contains("VM_SWAPPINESS=200"))
    assertTrue(conf.contains("IO_READ_AHEAD=32"))
  }

  @Test
  fun presetRecommendedKeepsThermalThrottling() {
    val recommended = ProfileSettings().withPreset(ProfilePreset.RECOMMENDED)
    assertFalse(recommended.has(ProfileGroup.THERMAL))
    assertEquals(ProfileGroup.entries.size - 1, recommended.enabledCount)
    assertTrue(
      recommended.conf().contains(
        "TWEAK_GROUPS=\"cpu gpu kernel sched stune io vm fs ksm doze network display renice system\"",
      ),
    )
  }

  @Test
  fun presetNoneAndAllAreTotal() {
    assertEquals(0, ProfileSettings().withPreset(ProfilePreset.NONE).enabledCount)
    assertEquals(
      ProfileGroup.entries.size,
      ProfileSettings(groups = emptySet()).withPreset(ProfilePreset.ALL).enabledCount,
    )
  }
}
