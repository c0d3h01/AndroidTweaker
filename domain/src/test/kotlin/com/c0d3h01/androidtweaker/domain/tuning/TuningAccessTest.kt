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


class TuningAccessTest {
  @Test fun noBackendDisablesEveryPrivilegedGroup() {
    TuningFeature.entries.forEach { assertFalse(it.available(AccessMode.NONE)) }
  }

  @Test fun adbShizukuAllowsShellGroupsButNotRootGroups() {
    assertTrue(TuningFeature.DISPLAY.available(AccessMode.SHIZUKU))
    assertTrue(TuningFeature.POWER.available(AccessMode.SHIZUKU))
    assertTrue(TuningFeature.PACKAGES.available(AccessMode.SHIZUKU))
    assertFalse(TuningFeature.CHARGING.available(AccessMode.SHIZUKU))
    assertFalse(TuningFeature.PROFILES.available(AccessMode.SHIZUKU))
    assertFalse(TuningFeature.THERMAL.available(AccessMode.SHIZUKU))
    assertFalse(TuningFeature.LOGGING.available(AccessMode.SHIZUKU))
  }

  @Test fun bothRootBackendsAllowAllGroups() {
    TuningFeature.entries.forEach {
      assertTrue(it.available(AccessMode.ROOT))
      assertTrue(it.available(AccessMode.SHIZUKU_ROOT))
    }
  }

  @Test fun aStaleCallbackCannotSaveUnavailableSettings() {
    val current = TuningSettings()
    val requested = current.copy(charging = ChargingSettings(chargeLimit = 80), throttleOff = true, disableLogs = true, forceDoze = true)
    assertEquals(current, TuningAccess.allowedChanges(current, requested, AccessMode.NONE))
    val adb = TuningAccess.allowedChanges(current, requested, AccessMode.SHIZUKU)
    assertEquals(current.charging, adb.charging)
    assertFalse(adb.throttleOff)
    assertFalse(adb.disableLogs)
    assertTrue(adb.forceDoze)
    assertEquals(requested, TuningAccess.allowedChanges(current, requested, AccessMode.ROOT))
  }
}
