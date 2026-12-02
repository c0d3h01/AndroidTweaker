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
      if (b.phantomLimit != 0 && a.phantomLimit == 0) add(EngineCommand.PhantomReset)
      if (b.forceDoze && !a.forceDoze) add(EngineCommand.DozeUnforce)
      (b.dozeWhitelist - a.dozeWhitelist).sorted().takeIf { it.isNotEmpty() }?.let { add(EngineCommand.DozeUnlist(it)) }
      ((b.heavyApps + b.lightApps) - (a.heavyApps + a.lightApps)).sorted().takeIf { it.isNotEmpty() }
        ?.let { add(EngineCommand.AppsStandard(it)) }
    }
  }
}
