package com.c0d3h01.androidtweaker.domain.tuning

/** The slowest and fastest speed a profile allows, in percent. Null: it leaves that chip alone. */
data class SpeedRange(val cpu: IntRange?, val gpu: IntRange?)

/** What the engine will set, as `cpu()` and `gpu()` in engine/src/profile.rs do. */
fun Profile.speedRange(settings: ProfileSettings): SpeedRange {
  val fastest = if (this == Profile.BATTERY) 70 else 100
  fun range(group: ProfileGroup, slowest: Int, limit: Int?): IntRange? {
    if (!settings.has(group)) return null
    val top = limit ?: fastest
    return minOf(slowest, top)..top
  }
  val (cpu, gpu) = when (this) {
    Profile.BATTERY, Profile.BALANCED -> 0 to 0
    Profile.PERFORMANCE -> 30 to 40
    Profile.GAMING -> 100 to 100
  }
  return SpeedRange(range(ProfileGroup.CPU, cpu, settings.cpuCeiling), range(ProfileGroup.GPU, gpu, settings.gpuCeiling))
}
