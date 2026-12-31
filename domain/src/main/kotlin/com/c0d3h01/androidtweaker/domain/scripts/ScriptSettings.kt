package com.c0d3h01.androidtweaker.domain.scripts

import com.c0d3h01.androidtweaker.domain.measure.asked
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import kotlinx.serialization.Serializable

/** When a script runs by itself: after the start of the phone, or after a mode is applied. */
enum class ScriptMoment(val key: String, val profile: Profile?) {
  START("boot", null),
  BATTERY("battery", Profile.BATTERY),
  BALANCED("balanced", Profile.BALANCED),
  PERFORMANCE("performance", Profile.PERFORMANCE),
  GAMING("gaming", Profile.GAMING),
  ;

  companion object {
    fun of(profile: Profile): ScriptMoment = entries.first { it.profile == profile }
  }
}

/** What the user chose for one script. */
@Serializable
data class ScriptChoice(
  /** The keys of its [ScriptMoment]s. */
  val runs: Set<String> = emptySet(),
  /** The hash of the text that the user agreed to run. */
  val approved: String? = null,
)

/** The choices for every script, by its id. */
@Serializable
data class ScriptSettings(
  val choices: Map<String, ScriptChoice> = emptyMap(),
  /** True while the start scripts run. Still true at the next start, they may have crashed the phone. */
  val startPending: Boolean = false,
) {
  operator fun get(id: String): ScriptChoice = choices[id] ?: ScriptChoice()

  fun runs(id: String, moment: ScriptMoment): Boolean = moment.key in this[id].runs

  fun with(id: String, moment: ScriptMoment, on: Boolean): ScriptSettings =
    change(id) { it.copy(runs = if (on) it.runs + moment.key else it.runs - moment.key) }

  fun approve(id: String, hash: String): ScriptSettings = change(id) { it.copy(approved = hash) }

  fun forget(id: String): ScriptSettings = copy(choices = choices - id)

  private fun change(id: String, change: (ScriptChoice) -> ScriptChoice) = copy(choices = choices + (id to change(this[id])))

  fun at(moment: ScriptMoment): List<String> = At(choices, moment.key).asked("scriptsAt")

  /** `SCRIPTS_<moment>="id id"` lines for the engine, beside the feature switches. */
  fun conf(): String = Conf(choices, ScriptMoment.entries.map { it.key }).asked("scriptsConf")
}

@Serializable
private data class At(val choices: Map<String, ScriptChoice>, val moment: String)

@Serializable
private data class Conf(val choices: Map<String, ScriptChoice>, val moments: List<String>)
