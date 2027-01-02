package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.meter.LiveMeasure
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

// The work is done in Rust, in `measure/src/battery.rs`.

private const val HOUR = 3_600_000L

/** How far back the drain rates look. */
const val DRAIN_WINDOW_MS = 6 * HOUR

/** How far back [overnightDrain] looks. */
const val OVERNIGHT_WINDOW_MS = 9 * HOUR

/** Drain in percent per hour, or null while nothing is known. A rough one is a first estimate. */
@Serializable
data class DrainRates(
  val screenOn: Float? = null,
  val screenOff: Float? = null,
  val screenOnRough: Boolean = false,
  val screenOffRough: Boolean = false,
) {
  fun of(screenOn: Boolean): Float? = if (screenOn) this.screenOn else screenOff

  /** Takes the best of this level history and what the meter measured. */
  fun refinedBy(live: LiveMeasure?): DrainRates = if (live == null) this else Refine(this, live).asked("refineDrain")
}

@Serializable
private data class Refine(val rates: DrainRates, val live: LiveMeasure)

@Serializable
private data class History(val samples: List<BatterySample>, val now: Long)

@Serializable
private data class Pace(val rates: DrainRates, val sessions: List<BatterySession>)

@Serializable
private data class Remaining(val rates: DrainRates, val reading: BatteryReading)

/** Drain over the last six hours, split by screen state. The rest of a long history stays here. */
fun drainRates(samples: List<BatterySample>, now: Long): DrainRates =
  History(samples.filter { now - it.at <= DRAIN_WINDOW_MS }, now).asked("drainRates")

fun drainRate(samples: List<BatterySample>, screenOn: Boolean, now: Long): Float? = drainRates(samples, now).of(screenOn)

/** Time left on battery, from measured drain or live current. */
fun estimateRemaining(rates: DrainRates, reading: BatteryReading): Long? = Remaining(rates, reading).asked("remaining")

/** Drain in percent per hour over a usual day with the screen on and off, or null while it isn't known. */
fun usualPace(rates: DrainRates, sessions: List<BatterySession>): Float? = Pace(rates, sessions).asked("pace")

fun estimateToFull(reading: BatteryReading): Long? = reading.asked("toFull")

/** Overnight discharge between two levels. */
@Serializable
data class OvernightDrain(val fromLevel: Int, val toLevel: Int, val durationMs: Long) {
  val drop: Int get() = fromLevel - toLevel
  val ratePerHour: Float get() = drop / (durationMs / HOUR.toFloat())
}

/** The longest stretch off the charger, or null when there is not enough data. */
fun overnightDrain(samples: List<BatterySample>, now: Long): OvernightDrain? = History(samples, now).asked("overnight")
