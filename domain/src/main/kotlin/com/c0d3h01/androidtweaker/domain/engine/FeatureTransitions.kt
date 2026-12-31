package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.measure.asked
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import kotlinx.serialization.Serializable

@Serializable
private data class Change(val before: TuningSettings, val after: TuningSettings, val failed: List<String> = emptyList())

/**
 * The engine's `feature` pass only applies what is switched on, so turning a
 * setting off would leave the device changed. These follow-up commands undo
 * exactly what the user turned off or removed between [before] and [after]. The rules are
 * in Rust, in `measure/src/engine.rs`.
 */
object FeatureTransitions {
  fun followUps(before: TuningSettings, after: TuningSettings): List<EngineCommand> =
    Change(before, after).asked<_, List<String>>("followUps").map(EngineCommand::of)

  /**
   * What the phone still has after the [failed] follow-ups, so that they come up
   * again next time. Null when nothing is left.
   */
  fun outstanding(before: TuningSettings, after: TuningSettings, failed: List<EngineCommand>): TuningSettings? =
    Change(before, after, failed.map { it.args }).asked("outstanding")
}
