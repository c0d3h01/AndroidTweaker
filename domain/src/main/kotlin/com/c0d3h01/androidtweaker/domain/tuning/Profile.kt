package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import kotlinx.serialization.Serializable

/**
 * Stored profile codes are stable; retired code 3 must never authorize a boot
 * reapply. [preferenceKey] keeps the 2.x per-profile prefix ("gaming").
 */
enum class Profile(val code: Int, val commandKey: String, val preferenceKey: String = commandKey) {
  BATTERY(1, "battery"),
  BALANCED(2, "balanced"),
  PERFORMANCE(4, "performance", "gaming"),
  ;

  companion object {
    fun fromCode(code: Int?): Profile? = entries.firstOrNull { it.code == code }
  }
}

/** The confirmed profile plus who applied it; boot reapply needs a root-confirmed apply. */
@Serializable
data class ProfileSelection(
  val code: Int = -1,
  val access: String? = null,
  val reapplyOnBoot: Boolean = false,
  val bootApplyPending: Boolean = false,
) {
  val profile: Profile? get() = Profile.fromCode(code)
  val accessMode: AccessMode? get() = AccessMode.fromName(access)

  fun canReapply(code: Int): Boolean =
    code != -1 && reapplyOnBoot && !bootApplyPending && accessMode == AccessMode.ROOT && profile?.code == code

  fun confirmed(profile: Profile, mode: AccessMode): ProfileSelection = copy(code = profile.code, access = mode.name, bootApplyPending = false)
}

enum class ProfileSection { CORE, MEMORY, POWER, NETWORK, DISPLAY, SYSTEM }

/** One apply_* family in the bundled engine; [key] matches `want()` in core/common.sh. */
enum class ProfileGroup(val key: String, val section: ProfileSection) {
  CPU("cpu", ProfileSection.CORE),
  GPU("gpu", ProfileSection.CORE),
  KERNEL("kernel", ProfileSection.CORE),
  SCHED("sched", ProfileSection.CORE),
  STUNE("stune", ProfileSection.CORE),
  IO("io", ProfileSection.CORE),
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

  fun sanitized(): ProfileSettings = copy(
    groups = enabledGroups.map { it.key }.toSet(),
    cpuCeiling = cpuCeiling?.coerceIn(CEILING_RANGE),
    gpuCeiling = gpuCeiling?.coerceIn(CEILING_RANGE),
    swappiness = swappiness?.coerceIn(SWAPPINESS_RANGE),
    readAheadKb = readAheadKb?.coerceIn(READ_AHEAD_RANGE),
  )

  /**
   * Shell fragment sourced by the profile script after its own values, so a
   * ceiling is a percentage of the device maximum rather than of the profile.
   */
  fun conf(): String {
    val clean = sanitized()
    val keys = ProfileGroup.entries.filter { clean.has(it) }.joinToString(" ") { it.key }
    return buildString {
      appendLine("# AndroidTweaker — generated per-profile overrides. Rewritten on every apply.")
      appendLine("TWEAK_GROUPS=\"$keys\"")
      clean.cpuCeiling?.let {
        // Engine 10+ applies the percentage per cluster; CPU_MAX_FREQ serves older engines.
        appendLine("CPU_CEILING_PCT=$it")
        appendLine("[ -n \"\${CPU_MAXFREQ:-}\" ] && CPU_MAX_FREQ=\$((CPU_MAXFREQ * $it / 100))")
      }
      clean.gpuCeiling?.let {
        appendLine("[ -n \"\${GPU_MAXFREQ:-}\" ] && GPU_MAX_FREQ_SET=\$((GPU_MAXFREQ * $it / 100))")
        // Snap to a step the GPU offers when the engine can read its table.
        appendLine("command -v gpu_freq >/dev/null 2>&1 && GPU_MAX_FREQ_SET=\$(gpu_freq ceil $it)")
      }
      clean.swappiness?.let { appendLine("VM_SWAPPINESS=$it") }
      clean.readAheadKb?.let { appendLine("IO_READ_AHEAD=$it") }
    }
  }

  companion object {
    val ALL_KEYS: Set<String> = ProfileGroup.entries.map { it.key }.toSet()
    val CEILING_RANGE = 20..100
    val SWAPPINESS_RANGE = 0..200
    val READ_AHEAD_RANGE = 32..4096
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

/** All three profiles' overrides, persisted as one document. */
@Serializable
data class ProfileOverrides(
  val byProfile: Map<String, ProfileSettings> = emptyMap(),
) {
  operator fun get(profile: Profile): ProfileSettings = byProfile[profile.commandKey] ?: ProfileSettings()

  fun with(profile: Profile, settings: ProfileSettings): ProfileOverrides =
    copy(byProfile = byProfile + (profile.commandKey to settings.sanitized()))
}
