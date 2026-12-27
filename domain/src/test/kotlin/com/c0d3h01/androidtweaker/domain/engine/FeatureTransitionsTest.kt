package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureTransitionsTest {
  @Test fun unchangedSettingsNeedNoFollowUps() {
    val s = TuningSettings(forceDoze = true, peakFps = 90, dozeWhitelist = setOf("a.b"))
    assertTrue(FeatureTransitions.followUps(s, s).isEmpty())
  }

  @Test fun displayChangesAreAppliedExplicitlyIncludingReset() {
    val wide = TuningSettings(resolution = Resolution.WIDE.key, peakFps = 60)
    assertEquals(
      listOf(EngineCommand.SetResolution(Resolution.DEFAULT), EngineCommand.PeakFps(0)),
      FeatureTransitions.followUps(wide, TuningSettings()),
    )
    assertEquals("resolution default", EngineCommand.SetResolution(Resolution.DEFAULT).args)
    assertEquals("fps 0", EngineCommand.PeakFps(0).args)
  }

  @Test fun turningThingsOffUndoesThem() {
    val before = TuningSettings(
      forceDoze = true, phantomLimit = 32,
      dozeWhitelist = setOf("com.keep.me", "com.drop.me"),
      heavyApps = setOf("com.game.one", "com.game.two"), lightApps = setOf("com.read.one"),
    )
    val after = before.copy(
      forceDoze = false, phantomLimit = 0, dozeWhitelist = setOf("com.keep.me"),
      heavyApps = setOf("com.game.one"), lightApps = setOf("com.game.two"),
    )
    assertEquals(
      listOf(
        EngineCommand.PhantomReset,
        EngineCommand.DozeUnforce,
        EngineCommand.DozeUnlist(listOf("com.drop.me")),
        EngineCommand.AppsStandard(listOf("com.read.one")),
      ),
      FeatureTransitions.followUps(before, after),
    )
  }

  @Test fun everySwitchThatStaysOnThePhoneIsUndone() {
    val before = TuningSettings(throttleOff = true, gpuLock = true, disableLogs = true, scanAlways = true, wifiSleep = true, doubleTapWake = true, lowMemory = LowMemory.KEEP.key)
    val undo = listOf(EngineCommand.ThrottleRestore, EngineCommand.GpuUnlock, EngineCommand.LogsRestore, EngineCommand.ScanOff, EngineCommand.WifiAwakeOff, EngineCommand.DoubleTapOff, EngineCommand.LowMemoryDefault)
    assertEquals(undo, FeatureTransitions.followUps(before, TuningSettings()))
    assertEquals(before, FeatureTransitions.outstanding(before, TuningSettings(), undo))
    assertTrue(FeatureTransitions.followUps(TuningSettings(), before).isEmpty())
  }

  @Test fun undoCommandsNeverNeedRoot() {
    listOf(
      EngineCommand.DozeNow, EngineCommand.LowMemoryDefault, EngineCommand.PhantomReset, EngineCommand.DozeUnlist(listOf("a.b")),
      EngineCommand.AppsStandard(listOf("a.b")), EngineCommand.SetResolution(Resolution.LOW), EngineCommand.PeakFps(60),
    ).forEach { assertTrue(it.args, !it.requiresRoot) }
  }

  @Test fun onlyFailedFollowUpsComeUpAgain() {
    val before = TuningSettings(
      forceDoze = true, phantomLimit = 32, peakFps = 60, resolution = Resolution.LOW.key,
      dozeWhitelist = setOf("com.drop.me"), heavyApps = setOf("com.game.one"), lightApps = setOf("com.read.one"),
    )
    val after = TuningSettings()
    val all = FeatureTransitions.followUps(before, after)
    assertEquals(6, all.size)
    assertEquals(null, FeatureTransitions.outstanding(before, after, emptyList()))
    all.forEach { failed ->
      val left = FeatureTransitions.outstanding(before, after, listOf(failed))!!
      assertEquals(listOf(failed), FeatureTransitions.followUps(left, after))
    }
    assertEquals(all, FeatureTransitions.followUps(FeatureTransitions.outstanding(before, after, all)!!, after))
  }
}
