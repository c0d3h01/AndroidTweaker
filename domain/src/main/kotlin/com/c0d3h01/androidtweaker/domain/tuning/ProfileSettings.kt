package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

enum class ProfileSection { CORE, MEMORY, POWER, NETWORK, DISPLAY, SYSTEM }

/** One group of the bundled engine; [key] matches its name in engine/src/profile.rs. */
enum class ProfileGroup(val key: String, val section: ProfileSection) {
  CPU("cpu", ProfileSection.CORE),
  GPU("gpu", ProfileSection.CORE),
  KERNEL("kernel", ProfileSection.CORE),
  SCHED("sched", ProfileSection.CORE),
  STUNE("stune", ProfileSection.CORE),
  IO("io", ProfileSection.MEMORY),
  VM("vm", ProfileSection.MEMORY),
  FS("fs", ProfileSection.MEMORY),
  KSM("ksm", ProfileSection.MEMORY),
  THERMAL("thermal", ProfileSection.POWER),
  DOZE("doze", ProfileSection.POWER),
  NETWORK("network", ProfileSection.NETWORK),
  DISPLAY("display", ProfileSection.DISPLAY),
  RENICE("renice", ProfileSection.SYSTEM),
  SYSTEM("system", ProfileSection.SYSTEM),
  ;

  companion object {
    fun fromKey(key: String): ProfileGroup? = entries.firstOrNull { it.key == key }
  }
}

enum class ProfilePreset { ALL, RECOMMENDED, NONE }

/**
 * Per-profile overrides. Null limits mean "keep what the profile ships", so a
 * fresh install applies exactly the built-in set.
 */
@Serializable
data class ProfileSettings(
  val groups: Set<String> = ALL_KEYS,
  val cpuCeiling: Int? = null,
  val gpuCeiling: Int? = null,
  val swappiness: Int? = null,
  val readAheadKb: Int? = null,
  val governor: String? = null,
) {
  val enabledGroups: Set<ProfileGroup> get() = groups.mapNotNull(ProfileGroup::fromKey).toSet()
  val enabledCount: Int get() = enabledGroups.size

  fun has(group: ProfileGroup): Boolean = group.key in groups

  fun toggle(group: ProfileGroup, on: Boolean): ProfileSettings =
    copy(groups = if (on) groups + group.key else groups - group.key)

  val preset: ProfilePreset?
    get() = when (enabledGroups) {
      ProfileGroup.entries.toSet() -> ProfilePreset.ALL
      emptySet<ProfileGroup>() -> ProfilePreset.NONE
      ProfileGroup.entries.toSet() - ProfileGroup.THERMAL -> ProfilePreset.RECOMMENDED
      else -> null
    }

  /** Recommended leaves thermal tuning alone; every other group remains selected. */
  fun withPreset(preset: ProfilePreset): ProfileSettings = when (preset) {
    ProfilePreset.ALL -> copy(groups = ALL_KEYS)
    ProfilePreset.RECOMMENDED -> copy(groups = ALL_KEYS - ProfileGroup.THERMAL.key)
    ProfilePreset.NONE -> copy(groups = emptySet())
  }

  /** Keeps to what is allowed. The rules are in Rust, in `measure/src/settings.rs`. */
  fun sanitized(): ProfileSettings = asked("cleanLimits")

  /** `KEY=value` lines for the engine. [refreshHz] is the rate of an app rule; without one the engine undoes an earlier one. */
  fun conf(refreshHz: Int = 0): String = ProfileConf(this, refreshHz).asked("limitsConf")

  companion object {
    val ALL_KEYS: Set<String> = ProfileGroup.entries.map { it.key }.toSet()
    val CEILING_OPTIONS = listOf(60, 75, 90, 100)
    val SWAPPINESS_OPTIONS = listOf(30, 60, 100, 140, 180)
    val READ_AHEAD_OPTIONS = listOf(64, 128, 256, 512, 1024)

    /** Reads the 2.x `tweak_groups` preference layout for one profile. */
    fun fromLegacy(prefs: Map<String, Any?>, profile: Profile): ProfileSettings {
      val prefix = "${profile.preferenceKey}."
      val stored = ProfileGroup.entries.filter { prefs.containsKey(prefix + it.key) }
      // A profile saved before groups existed has no keys: keep every group.
      val groups = if (stored.isEmpty()) ALL_KEYS else stored.filter { prefs[prefix + it.key] as? Boolean ?: true }.map { it.key }.toSet()
      fun int(key: String): Int? = (prefs[prefix + key] as? Number)?.toInt()
      return ProfileSettings(groups, int("cpuCeiling"), int("gpuCeiling"), int("swappiness"), int("readAhead")).sanitized()
    }
  }
}

@Serializable
private data class ProfileConf(val limits: ProfileSettings, val refreshHz: Int)

/** All profiles' overrides, persisted as one document. */
@Serializable
data class ProfileOverrides(
  val byProfile: Map<String, ProfileSettings> = emptyMap(),
) {
  operator fun get(profile: Profile): ProfileSettings = byProfile[profile.commandKey] ?: ProfileSettings()

  fun with(profile: Profile, settings: ProfileSettings): ProfileOverrides =
    copy(byProfile = byProfile + (profile.commandKey to settings.sanitized()))
}
