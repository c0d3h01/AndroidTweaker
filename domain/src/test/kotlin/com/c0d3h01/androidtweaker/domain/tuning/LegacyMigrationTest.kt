package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 3.0 stores import the 2.x SharedPreferences without losing a setting. */
class LegacyMigrationTest {
  @Test fun featureSwitchesKeepEveryKey() {
    val legacy = mapOf<String, Any?>(
      "chargeLimit" to 80, "chargeBypass" to true, "tempFuse" to 45,
      "throttleOff" to true, "forceDoze" to true, "dozeWhitelist" to setOf("com.a.b"),
      "autoDataSaver" to true, "autoPowerSave" to true, "killBackground" to true, "disableLogs" to true,
      "phantomLimit" to 16, "wifiSleep" to true, "scanAlways" to true,
      "heavyApps" to setOf("com.game.x"), "lightApps" to setOf("com.read.y"), "bloat" to setOf("com.oem.z"),
      "resolution" to "16:9", "peakFps" to 90,
    )
    val s = TuningSettings.fromLegacy(legacy)
    assertEquals(ChargingSettings(80, true, 45), s.charging)
    assertTrue(s.throttleOff && s.forceDoze && s.autoDataSaver && s.autoPowerSave && s.killBackground && s.disableLogs)
    assertTrue(s.wifiSleep && s.scanAlways)
    assertEquals(16, s.phantomLimit)
    assertEquals(setOf("com.a.b"), s.dozeWhitelist)
    assertEquals(setOf("com.game.x"), s.heavyApps)
    assertEquals(setOf("com.read.y"), s.lightApps)
    assertEquals(setOf("com.oem.z"), s.bloat)
    assertEquals(Resolution.WIDE, s.resolutionPreset)
    assertEquals(90, s.peakFps)
  }

  @Test fun emptyLegacyStoreIsDefault() {
    assertEquals(TuningSettings(), TuningSettings.fromLegacy(emptyMap()))
  }

  @Test fun profileGroupsUseTheLegacyGamingPrefix() {
    val legacy = mapOf<String, Any?>(
      "gaming.cpu" to true, "gaming.gpu" to false, "gaming.thermal" to false,
      "gaming.cpuCeiling" to 75, "gaming.readAhead" to 512,
      "battery.cpu" to false,
    )
    assertEquals(ProfileSettings(), ProfileSettings.fromLegacy(legacy, Profile.GAMING))
    val perf = ProfileSettings.fromLegacy(legacy, Profile.PERFORMANCE)
    assertEquals(setOf("cpu"), perf.groups)
    assertEquals(75, perf.cpuCeiling)
    assertEquals(512, perf.readAheadKb)
    assertNull(perf.swappiness)
    assertEquals(emptySet<String>(), ProfileSettings.fromLegacy(legacy, Profile.BATTERY).groups)
    assertEquals(ProfileSettings.ALL_KEYS, ProfileSettings.fromLegacy(legacy, Profile.BALANCED).groups)
  }

  @Test fun bootReapplyNeedsRootConfirmedCurrentProfile() {
    val selection = ProfileSelection(code = 4, access = AccessMode.ROOT.name, reapplyOnBoot = true)
    assertTrue(selection.canReapply(4))
    assertFalse(selection.canReapply(2))
    assertFalse(selection.copy(access = AccessMode.SHIZUKU_ROOT.name).canReapply(4))
    assertFalse(selection.copy(reapplyOnBoot = false).canReapply(4))
    assertFalse(ProfileSelection(code = 3, access = "ROOT", reapplyOnBoot = true).canReapply(3))
  }

  @Test fun overridesAreStoredPerProfile() {
    val o = ProfileOverrides().with(Profile.BATTERY, ProfileSettings(cpuCeiling = 5))
    assertEquals(20, o[Profile.BATTERY].cpuCeiling)
    assertEquals(ProfileSettings(), o[Profile.PERFORMANCE])
  }
}
