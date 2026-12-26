package com.c0d3h01.androidtweaker.domain.tuning

import kotlinx.serialization.Serializable

/**
 * Smart switching: rules that pick a profile from what the phone is doing.
 * The profile the user applied by hand stays the base and is restored when no
 * rule matches. Zero turns a numeric rule off.
 */
@Serializable
data class AutoProfileSettings(
  val enabled: Boolean = false,
  /** Foreground apps that get Performance (games, cameras, editors). */
  val performanceApps: Set<String> = emptySet(),
  /** Foreground apps that get Battery (readers, music, maps on a long drive). */
  val batteryApps: Set<String> = emptySet(),
  /** At or below this level, unplugged, use Battery. */
  val lowBattery: Int = 20,
  /** At or above this battery temperature (°C), use Battery until it cools. */
  val thermalLimit: Int = 42,
  val night: Boolean = false,
  /** Minutes after midnight; a window may cross midnight. */
  val nightStart: Int = 23 * 60,
  val nightEnd: Int = 7 * 60,
  /** Profile code to use while charging, or -1 to keep the base. */
  val chargingProfile: Int = -1,
) {
  val charging: Profile? get() = Profile.fromCode(chargingProfile)

  /** App rules need the foreground app, which needs Usage access. */
  val hasAppRules: Boolean get() = performanceApps.isNotEmpty() || batteryApps.isNotEmpty()

  fun sanitized(): AutoProfileSettings {
    val battery = batteryApps.mapNotNull(TuningSettings::cleanPackage).toSet()
    return copy(
      // An app cannot be in both lists; Battery wins the tie as the safer choice.
      performanceApps = performanceApps.mapNotNull(TuningSettings::cleanPackage).toSet() - battery,
      batteryApps = battery,
      lowBattery = if (lowBattery == 0) 0 else lowBattery.coerceIn(LOW_BATTERY_RANGE),
      thermalLimit = if (thermalLimit == 0) 0 else thermalLimit.coerceIn(THERMAL_RANGE),
      nightStart = nightStart.mod(DAY_MINUTES),
      nightEnd = nightEnd.mod(DAY_MINUTES),
      chargingProfile = charging?.code ?: -1,
    )
  }

  fun inNight(minuteOfDay: Int): Boolean {
    if (!night || nightStart == nightEnd) return false
    return if (nightStart < nightEnd) minuteOfDay in nightStart until nightEnd
    else minuteOfDay >= nightStart || minuteOfDay < nightEnd
  }

  companion object {
    const val DAY_MINUTES = 24 * 60
    val LOW_BATTERY_RANGE = 5..50
    val THERMAL_RANGE = 36..50
    val LOW_BATTERY_OPTIONS = listOf(0, 15, 20, 30)
    val THERMAL_OPTIONS = listOf(0, 40, 42, 45)
  }
}

/** Why Smart switching chose a profile, highest priority first. */
enum class AutoReason { THERMAL, LOW_BATTERY, APP, NIGHT, CHARGING, BASE }

/** One observation of the phone. [foreground] is null when unknown or the screen is off. */
data class AutoInputs(
  val level: Int,
  val charging: Boolean,
  val tempC: Float?,
  val foreground: String?,
  val minuteOfDay: Int,
  val now: Long,
)

/** What the policy remembers between observations. */
data class AutoState(
  /** The profile on the device, as far as Smart switching knows. */
  val profile: Profile? = null,
  val reason: AutoReason = AutoReason.BASE,
  /** When [profile] was applied. */
  val since: Long = 0L,
  val thermalHold: Boolean = false,
  val lowHold: Boolean = false,
  /** A non-urgent change waiting to prove it is not a blip. */
  val pending: Profile? = null,
  val pendingSince: Long = 0L,
  /** The last apply didn't finish, so [profile] may be only partly on the device. */
  val unfinished: Boolean = false,
)

data class AutoDecision(
  /** Apply this profile now, or null to leave the device alone. */
  val apply: Profile?,
  val target: Profile,
  val reason: AutoReason,
  val state: AutoState,
  /** When to look again even if nothing else changes, or null. */
  val recheckInMs: Long?,
)

/**
 * Pure decision logic, built like a flight controller: a strict priority
 * order, hysteresis on the analog inputs so they cannot chatter around a
 * threshold, and a settle time plus minimum dwell so a glance at another app
 * does not cost two profile applies. Safety (temperature) is never delayed.
 */
object AutoProfilePolicy {
  /** Minimum time between non-urgent switches. */
  const val DWELL_MS = 30_000L
  /** How long a non-urgent target must hold before it is applied. */
  const val SETTLE_MS = 10_000L
  /** The phone must cool this far below the limit before the thermal hold lifts. */
  const val THERMAL_RELEASE_C = 3
  /** The level must rise this far above the threshold before the low-battery hold lifts. */
  const val LOW_RELEASE = 5

  fun decide(settings: AutoProfileSettings, base: Profile, inputs: AutoInputs, state: AutoState): AutoDecision {
    val s = settings.sanitized()
    val temp = inputs.tempC
    val thermalHold = s.thermalLimit > 0 && temp != null &&
      (temp >= s.thermalLimit || (state.thermalHold && temp > s.thermalLimit - THERMAL_RELEASE_C))
    val lowHold = s.lowBattery > 0 && !inputs.charging &&
      (inputs.level <= s.lowBattery || (state.lowHold && inputs.level < s.lowBattery + LOW_RELEASE))
    val app = inputs.foreground
    val (target, reason) = when {
      thermalHold -> Profile.BATTERY to AutoReason.THERMAL
      lowHold -> Profile.BATTERY to AutoReason.LOW_BATTERY
      app != null && app in s.batteryApps -> Profile.BATTERY to AutoReason.APP
      app != null && app in s.performanceApps -> Profile.PERFORMANCE to AutoReason.APP
      s.inNight(inputs.minuteOfDay) -> Profile.BATTERY to AutoReason.NIGHT
      inputs.charging && s.charging != null -> s.charging!! to AutoReason.CHARGING
      else -> base to AutoReason.BASE
    }
    val held = state.copy(thermalHold = thermalHold, lowHold = lowHold)
    val current = state.profile ?: base

    if (target == current && !state.unfinished) {
      return AutoDecision(null, target, reason, held.copy(profile = current, reason = reason, pending = null), null)
    }
    // Thermal protection takes precedence over the app-switch debounce.
    if (reason == AutoReason.THERMAL) return switched(target, reason, held, inputs.now)

    val pendingSince = if (state.pending == target) state.pendingSince else inputs.now
    val readyAt = if (reason == AutoReason.APP) pendingSince + 4_000L
      else maxOf(pendingSince + SETTLE_MS, state.since + DWELL_MS)
    return if (inputs.now >= readyAt) {
      switched(target, reason, held, inputs.now)
    } else {
      AutoDecision(null, target, reason, held.copy(profile = current, pending = target, pendingSince = pendingSince), readyAt - inputs.now)
    }
  }

  private fun switched(target: Profile, reason: AutoReason, state: AutoState, now: Long) = AutoDecision(
    apply = target,
    target = target,
    reason = reason,
    state = state.copy(profile = target, unfinished = false, reason = reason, since = now, pending = null, pendingSince = 0L),
    recheckInMs = null,
  )
}
