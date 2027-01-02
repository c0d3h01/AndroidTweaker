package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** A profile together with what an app rule adds to it. Zero and null add nothing. */
@Serializable
data class Tune(val profile: Profile, val refreshHz: Int = 0, val cpuCeiling: Int? = null)

/** What one app gets while it is on screen. The defaults change nothing. */
@Serializable
data class AppRule(
  /** Profile code, or -1 for the user's own profile. */
  val profileCode: Int = -1,
  /** Refresh rate in Hz, or 0 to leave it alone. */
  val refreshHz: Int = 0,
  /** CPU limit in percent, or null for what the profile sets. */
  val cpuCeiling: Int? = null,
) {
  val profile: Profile? get() = Profile.fromCode(profileCode)
  val isEmpty: Boolean get() = this == AppRule()
}

/**
 * Smart switching: rules that pick a profile from what the phone is doing.
 * The profile the user applied by hand stays the base and is restored when no
 * rule matches. Zero turns a numeric rule off.
 */
@Serializable
data class AutoProfileSettings(
  val enabled: Boolean = false,
  /** Picks a mode for apps without a rule from how hard they make the phone work. */
  val detect: Boolean = false,
  /** Rules for the app on screen, by package name. */
  val apps: Map<String, AppRule> = emptyMap(),
  /** The two lists that versions up to 3.6 had. [sanitized] turns them into [apps]. */
  val performanceApps: Set<String> = emptySet(),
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
  /** When the battery won't last until this minute of the day, use Battery. -1 turns it off. */
  val lastsUntil: Int = -1,
) {
  val charging: Profile? get() = Profile.fromCode(chargingProfile)

  val hasAppRules: Boolean get() = apps.isNotEmpty()

  /** Needs to know the app on screen, which needs Usage access. */
  val watchesApps: Boolean get() = hasAppRules || detect

  val hasLegacyApps: Boolean get() = performanceApps.isNotEmpty() || batteryApps.isNotEmpty()

  /** Sets the rule of one app. An empty rule is removed. */
  fun withApp(packageName: String, rule: AppRule): AutoProfileSettings =
    copy(apps = if (rule.isEmpty) apps - packageName else apps + (packageName to rule))

  /** Keeps to what is allowed, and turns [performanceApps] and [batteryApps] into rules. */
  fun sanitized(): AutoProfileSettings = asked("cleanAutomatic")

  companion object {
    val LOW_BATTERY_OPTIONS = listOf(0, 15, 20, 30)
    val THERMAL_OPTIONS = listOf(0, 40, 42, 45)
    val LASTS_UNTIL_OPTIONS = listOf(-1, 18 * 60, 20 * 60, 22 * 60, 0)
  }
}

/** Why Smart switching chose a profile, highest priority first. */
enum class AutoReason { THERMAL, LOW_BATTERY, APP, NIGHT, CHARGING, WONT_LAST, DETECTED, BASE }

/** One observation of the phone. [foreground] is null when unknown or the screen is off. */
@Serializable
data class AutoInputs(
  val level: Int,
  val charging: Boolean,
  val tempC: Float?,
  val foreground: String?,
  val minuteOfDay: Int,
  val now: Long,
  /** What was found out about the app on screen. */
  val detected: FoundApp? = null,
  /** Drain in percent per hour over a usual day, if it is known. */
  val pace: Float? = null,
)

/** What the policy remembers between observations. */
@Serializable
data class AutoState(
  /** What is on the device, as far as Smart switching knows. */
  val tune: Tune? = null,
  val reason: AutoReason = AutoReason.BASE,
  /** When [tune] was applied. */
  val since: Long = 0L,
  val thermalHold: Boolean = false,
  val lowHold: Boolean = false,
  /** The battery won't last. This saves until the charger or the chosen time. */
  val lastHold: Boolean = false,
  /** A non-urgent change waiting to prove it is not a blip. */
  val pending: Tune? = null,
  val pendingSince: Long = 0L,
  /** The last apply didn't finish, so [tune] may be only partly on the device. */
  val unfinished: Boolean = false,
)

@Serializable
data class AutoDecision(
  /** Apply this now, or null to leave the device alone. */
  val apply: Tune?,
  val target: Tune,
  val reason: AutoReason,
  val state: AutoState,
  /** When to look again even if nothing else changes, or null. */
  val recheckInMs: Long?,
)

@Serializable
private data class Decide(val settings: AutoProfileSettings, val base: Profile, val inputs: AutoInputs, val state: AutoState)

/** What to do now. It is decided in Rust, in `measure/src/automatic.rs`. */
object AutoProfilePolicy {
  fun decide(settings: AutoProfileSettings, base: Profile, inputs: AutoInputs, state: AutoState): AutoDecision =
    Decide(settings, base, inputs, state).asked("automatic")
}
