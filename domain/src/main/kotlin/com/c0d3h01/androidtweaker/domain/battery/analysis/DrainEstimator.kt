package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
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

/** The parts of a [BatteryReading] that say how long it lasts. */
@Serializable
private data class Lasting(
  val level: Int?, val plugged: Boolean, val screenOn: Boolean, val currentMa: Int?, val capacityMah: Int?, val live: LiveMeasure?, val systemToFullMs: Long?,
) {
  constructor(of: BatteryReading) : this(of.level, of.isPlugged, of.screenOn, of.currentMa, of.capacityMah, of.live, of.systemToFullMs)
}

@Serializable
private data class Remaining(val rates: DrainRates, val reading: Lasting)

/** Drain over the last six hours, split by screen state. */
fun drainRates(samples: List<BatterySample>, now: Long): DrainRates = History(samples, now).asked("drainRates")

fun drainRate(samples: List<BatterySample>, screenOn: Boolean, now: Long): Float? = drainRates(samples, now).of(screenOn)

/** Time left on battery, from measured drain or live current. */
fun estimateRemaining(rates: DrainRates, reading: BatteryReading): Long? = Remaining(rates, Lasting(reading)).asked("remaining")

fun estimateToFull(reading: BatteryReading): Long? = Lasting(reading).asked("toFull")

/** Overnight discharge between two levels. */
@Serializable
data class OvernightDrain(val fromLevel: Int, val toLevel: Int, val durationMs: Long) {
  val drop: Int get() = fromLevel - toLevel
  val ratePerHour: Float get() = drop / (durationMs / HOUR.toFloat())
}

/** The longest stretch off the charger, or null when there is not enough data. */
fun overnightDrain(samples: List<BatterySample>, now: Long): OvernightDrain? = History(samples, now).asked("overnight")
