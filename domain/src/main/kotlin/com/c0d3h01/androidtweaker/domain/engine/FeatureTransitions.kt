package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings

/**
 * The engine's `feature` pass only applies what is switched on, so turning a
 * setting off would leave the device changed. These follow-up commands undo
 * exactly what the user turned off or removed between [before] and [after].
 */
object FeatureTransitions {
  fun followUps(before: TuningSettings, after: TuningSettings): List<EngineCommand> {
    val b = before.sanitized()
    val a = after.sanitized()
    return buildList {
      if (a.resolutionPreset != b.resolutionPreset) add(EngineCommand.SetResolution(a.resolutionPreset))
      if (a.peakFps != b.peakFps) add(EngineCommand.PeakFps(a.peakFps))
      if (b.throttleOff && !a.throttleOff) add(EngineCommand.ThrottleRestore)
      if (b.gpuLock && !a.gpuLock) add(EngineCommand.GpuUnlock)
      if (b.disableLogs && !a.disableLogs) add(EngineCommand.LogsRestore)
      if (b.scanAlways && !a.scanAlways) add(EngineCommand.ScanOff)
      if (b.wifiSleep && !a.wifiSleep) add(EngineCommand.WifiAwakeOff)
      if (b.doubleTapWake && !a.doubleTapWake) add(EngineCommand.DoubleTapOff)
      if (b.lowMemory.isNotEmpty() && a.lowMemory.isEmpty()) add(EngineCommand.LowMemoryDefault)
      if (b.phantomLimit != 0 && a.phantomLimit == 0) add(EngineCommand.PhantomReset)
      if (b.forceDoze && !a.forceDoze) add(EngineCommand.DozeUnforce)
      (b.dozeWhitelist - a.dozeWhitelist).sorted().takeIf { it.isNotEmpty() }?.let { add(EngineCommand.DozeUnlist(it)) }
      ((b.heavyApps + b.lightApps) - (a.heavyApps + a.lightApps)).sorted().takeIf { it.isNotEmpty() }
        ?.let { add(EngineCommand.AppsStandard(it)) }
    }
  }

  /**
   * What the phone still has after the [failed] follow-ups, so that they come up
   * again next time. Null when nothing is left.
   */
  fun outstanding(before: TuningSettings, after: TuningSettings, failed: List<EngineCommand>): TuningSettings? =
    failed.fold(after) { left, command ->
      when (command) {
        is EngineCommand.SetResolution -> left.copy(resolution = before.resolution)
        is EngineCommand.PeakFps -> left.copy(peakFps = before.peakFps)
        EngineCommand.ThrottleRestore -> left.copy(throttleOff = before.throttleOff)
        EngineCommand.GpuUnlock -> left.copy(gpuLock = before.gpuLock)
        EngineCommand.LogsRestore -> left.copy(disableLogs = before.disableLogs)
        EngineCommand.ScanOff -> left.copy(scanAlways = before.scanAlways)
        EngineCommand.WifiAwakeOff -> left.copy(wifiSleep = before.wifiSleep)
        EngineCommand.DoubleTapOff -> left.copy(doubleTapWake = before.doubleTapWake)
        EngineCommand.LowMemoryDefault -> left.copy(lowMemory = before.lowMemory)
        EngineCommand.PhantomReset -> left.copy(phantomLimit = before.phantomLimit)
        EngineCommand.DozeUnforce -> left.copy(forceDoze = before.forceDoze)
        is EngineCommand.DozeUnlist -> left.copy(dozeWhitelist = left.dozeWhitelist + command.packages)
        is EngineCommand.AppsStandard -> left.copy(heavyApps = left.heavyApps + command.packages)
        else -> left
      }
    }.takeIf { failed.isNotEmpty() }
}
