package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.measure.asked
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import kotlinx.serialization.Serializable

/** What a chosen app got from Android. [NOT_LOWERED]: the phone accepts a lower resolution and keeps the full one. */
enum class ModeState { ON, LOWERED, NOT_LOWERED, UNSUPPORTED, NOT_A_GAME, NOT_INSTALLED, OFF, UNKNOWN }

/** [canLower]: it has no performance mode, and Android lets it run with a lower resolution. [answer]: Android's own words. */
@Serializable
data class AppMode(val state: ModeState, val canLower: Boolean = false, val answer: String = "") {
  companion object {
    /** By package, from the output of [EngineCommand.AppModes]. The rules are in Rust, in `measure/src/engine.rs`. */
    fun parse(output: String, tuning: TuningSettings): Map<String, AppMode> = Question(output, tuning).asked("appModes")
  }
}

@Serializable
private data class Question(val output: String, val tuning: TuningSettings)
