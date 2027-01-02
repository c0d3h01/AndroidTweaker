package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

// Measuring and the decisions are in Rust, in `measure/src/sleep.rs`.

/** Android's counters of each app at one moment. */
@Serializable
data class SleepCounters(val capacity: Float, val apps: Map<String, AppCounter>) {
  companion object {
    /** Reads what the engine's `drain` command printed. Null when Android told nothing. */
    fun parse(output: String): SleepCounters? = output.asked("sleepCounters")
  }
}

@Serializable
data class AppCounter(val mah: Float, val awakeMs: Long, val serviceMs: Long)

/** What an app used in the background. [service]: it worked for the user, such as music or navigation. */
@Serializable
data class BackgroundUse(val percent: Float, val awakeMs: Long, val service: Boolean)

/** One time with the screen off. */
@Serializable
data class SleepPeriod(val at: Long, val apps: Map<String, BackgroundUse>)

/** An app that sleeps. [percent] is what it had used when it was put to sleep for the user. */
@Serializable
data class Sleeper(val since: Long, val deep: Boolean = false, val auto: Boolean = false, val percent: Float = 0f, val awakeMs: Long = 0)

/** What is known about an installed app. */
@Serializable
data class SleepApp(
  val name: String,
  /** The user installed it. */
  val own: Boolean,
  /** It has to stay awake. */
  val kept: Boolean = false,
  /** When it was last opened, or installed if that is later. Null without usage access. */
  val usedAt: Long? = null,
  /** On how many of the last seven days it was opened. */
  val days: Int = 0,
)

enum class SleepGroup { READY, ASLEEP, AWAKE, OTHER }

@Serializable
data class SleepJudged(
  val group: SleepGroup,
  /** Background use in the last 24 hours. */
  val percent: Float = 0f,
  val awakeMs: Long = 0,
  val unusedDays: Long? = null,
  /** It sleeps, but the user opened it since. */
  val opened: Boolean = false,
  /** It uses more than it may and should sleep. */
  val drains: Boolean = false,
  val service: Boolean = false,
)

/** What the app keeps about sleeping apps. */
@Serializable
data class Sleeping(
  /** Puts apps that drain the battery to sleep without asking. Never to deep sleep. */
  val enabled: Boolean = false,
  val asleep: Map<String, Sleeper> = emptyMap(),
  /** Apps that the user woke. They are never put to sleep without asking again. */
  val awake: Set<String> = emptySet(),
  val periods: List<SleepPeriod> = emptyList(),
) {
  /** The monitor has something to do for this. */
  val active: Boolean get() = enabled || asleep.isNotEmpty()

  fun judge(apps: List<SleepApp>, now: Long): Map<String, SleepJudged> = Judge(apps, asleep, periods, now).asked("sleepJudge")

  /** Adds what each app used between two readings of the counters. */
  fun measured(before: SleepCounters, after: SleepCounters, now: Long): Sleeping =
    copy(periods = Measured(periods, before, after, now).asked("sleepMeasured"))

  fun withAsleep(names: Collection<String>, sleeper: (String) -> Sleeper): Sleeping =
    copy(asleep = asleep + names.associateWith(sleeper), awake = awake - names.toSet())

  /** [stay]: the user wants it, so they also stay awake. */
  fun withAwake(names: Collection<String>, stay: Boolean): Sleeping =
    copy(asleep = asleep - names.toSet(), awake = if (stay) awake + names else awake)
}

@Serializable
private data class Judge(val apps: List<SleepApp>, val asleep: Map<String, Sleeper>, val periods: List<SleepPeriod>, val now: Long)

@Serializable
private data class Measured(val periods: List<SleepPeriod>, val before: SleepCounters, val after: SleepCounters, val now: Long)
