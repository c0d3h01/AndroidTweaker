package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.meter.CountedDrain
import com.c0d3h01.androidtweaker.domain.battery.meter.LiveMeasure
import kotlin.math.abs

private const val HOUR = 3_600_000L

/** How far back the drain rates look. */
const val DRAIN_WINDOW_MS = 6 * HOUR

/** With the screen on, samples are at most a minute apart: a longer gap wasn't watched. */
private const val SCREEN_ON_GAP_MS = 5 * 60_000L

/** The level is a whole percent, so a smaller drop can be off by more than a fifth. */
private const val SETTLED_DROP = 5

/** Counted for this long, the charge counter beats the level history. */
private const val LONG_COUNT_MS = 10 * 60_000L
private const val SHORT_COUNT_MS = 3 * 60_000L
private const val SETTLED_ERROR = 0.05f

/** Drain in percent per hour, or null while nothing is known. A rough one is a first estimate. */
data class DrainRates(
  val screenOn: Float? = null,
  val screenOff: Float? = null,
  val screenOnRough: Boolean = false,
  val screenOffRough: Boolean = false,
) {
  fun of(screenOn: Boolean): Float? = if (screenOn) this.screenOn else screenOff

  /** Takes the best of this level history and what the meter measured. */
  fun refinedBy(live: LiveMeasure?): DrainRates {
    if (live == null) return this
    val on = best(Drain.of(screenOn, screenOnRough), live.screenOn, live.nowPerHour)
    val off = best(Drain.of(screenOff, screenOffRough), live.screenOff, null)
    return DrainRates(on?.perHour, off?.perHour, on?.rough == true, off?.rough == true)
  }
}

private data class Drain(val perHour: Float, val rough: Boolean) {
  companion object {
    fun of(perHour: Float?, rough: Boolean) = perHour?.let { Drain(it, rough) }
  }
}

private fun best(history: Drain?, counted: CountedDrain?, now: Float?): Drain? {
  val exact = counted?.takeIf { it.error <= SETTLED_ERROR && it.ms >= SHORT_COUNT_MS }?.let { Drain(it.perHour, false) }
  return exact?.takeIf { counted.ms >= LONG_COUNT_MS }
    ?: history?.takeUnless { it.rough }
    ?: exact
    ?: now?.let { Drain(it, true) }
    ?: counted?.let { Drain(it.perHour, true) }
    ?: history
}

fun drainRates(samples: List<BatterySample>, now: Long): DrainRates {
  val on = levelDrain(samples, screenOn = true, now)
  val off = levelDrain(samples, screenOn = false, now)
  return DrainRates(on?.perHour, off?.perHour, on?.rough == true, off?.rough == true)
}

fun drainRate(samples: List<BatterySample>, screenOn: Boolean, now: Long): Float? = levelDrain(samples, screenOn, now)?.perHour

/**
 * Drain in percent per hour over the last six hours, split by screen state. Each
 * sample accounts for the time up to the next one, so time in the other screen
 * state or on the charger never counts.
 */
private fun levelDrain(samples: List<BatterySample>, screenOn: Boolean, now: Long): Drain? {
  var time = 0L
  var drop = 0
  var previous: BatterySample? = null
  for (sample in samples) {
    if (sample.level !in 0..100 || now - sample.at > DRAIN_WINDOW_MS) continue
    val from = previous
    previous = sample
    if (from == null || from.charging || from.screenOn != screenOn) continue
    val gap = sample.at - from.at
    // A higher level means it was charged in between.
    if (sample.level > from.level || (screenOn && gap > SCREEN_ON_GAP_MS)) continue
    time += gap
    drop += from.level - sample.level
  }
  val hours = time / HOUR.toFloat()
  // Without a drop, all that is known is that it's slow.
  if (hours < 0.15f || drop == 0) return null
  return Drain((drop / hours).coerceAtMost(60f), rough = drop < SETTLED_DROP)
}

/** Time left on battery, from measured drain or live current. */
fun estimateRemaining(rates: DrainRates, reading: BatteryReading): Long? {
  val level = reading.level ?: return null
  if (reading.isPlugged) return null
  val rate = rates.refinedBy(reading.live).of(reading.screenOn)
  if (rate != null && rate > 0.2f) return (level / rate * HOUR).toLong()
  val current = abs(reading.live?.averageMa ?: reading.currentMa ?: return null)
  val capacity = reading.capacityMah ?: return null
  if (current < 20) return null
  return ((capacity * level / 100f) / current * HOUR).toLong()
}

fun estimateToFull(reading: BatteryReading): Long? {
  val level = reading.level ?: return null
  if (!reading.isPlugged || level >= 100) return null
  // Android knows how this phone slows down near full.
  reading.systemToFullMs?.takeIf { it > 0 }?.let { return it }
  // Below zero the charger can't keep up, so the battery never gets full.
  val current = reading.live?.averageMa ?: reading.currentMa ?: return null
  val capacity = reading.capacityMah ?: return null
  if (current < 20) return null
  return ((capacity * (100 - level) / 100f) / current * HOUR).toLong()
}

/** Overnight discharge between [from] and [to], or null when there is not enough data. */
data class OvernightDrain(val fromLevel: Int, val toLevel: Int, val durationMs: Long) {
  val drop: Int get() = fromLevel - toLevel
  val ratePerHour: Float get() = drop / (durationMs / HOUR.toFloat())
}

/** How far back [overnightDrain] looks. */
const val OVERNIGHT_WINDOW_MS = 9 * HOUR

/** The longest stretch off the charger, so a top-up in the night doesn't hide the drain. */
fun overnightDrain(samples: List<BatterySample>, now: Long): OvernightDrain? {
  val stretches = mutableListOf(mutableListOf<BatterySample>())
  for (sample in samples) {
    if (sample.at < now - OVERNIGHT_WINDOW_MS) continue
    val current = stretches.last()
    if (sample.charging || current.lastOrNull()?.let { sample.level > it.level } == true) stretches += mutableListOf<BatterySample>()
    if (!sample.charging) stretches.last() += sample
  }
  val points = stretches.filter { it.size >= 3 }.maxByOrNull { it.last().at - it.first().at } ?: return null
  val first = points.first()
  val last = points.last()
  val duration = last.at - first.at
  if (duration < 2 * HOUR || first.level <= last.level) return null
  return OvernightDrain(first.level, last.level, duration)
}
