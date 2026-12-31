package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** The slowest and fastest speed a profile allows, in percent. Null: it leaves that chip alone. */
data class SpeedRange(val cpu: IntRange?, val gpu: IntRange?)

@Serializable
private data class Limited(val profile: Profile, val limits: ProfileSettings)

/** Both speeds of each chip, the slowest first. */
@Serializable
private data class Speeds(val cpu: List<Int>?, val gpu: List<Int>?)

/** What the engine will set. */
fun Profile.speedRange(settings: ProfileSettings): SpeedRange {
  val speeds: Speeds = Limited(this, settings).asked("speedRange")
  fun List<Int>.range() = first()..last()
  return SpeedRange(speeds.cpu?.range(), speeds.gpu?.range())
}
