package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import kotlin.math.abs

private const val HOUR = 3_600_000L

/** How far back the drain rates look. */
const val DRAIN_WINDOW_MS = 6 * HOUR

/** With the screen on, samples are at most a minute apart: a longer gap wasn't watched. */
private const val SCREEN_ON_GAP_MS = 5 * 60_000L

/** Measured drain in percent per hour, or null while there is too little data. */
data class DrainRates(val screenOn: Float? = null, val screenOff: Float? = null) {
  fun of(screenOn: Boolean): Float? = if (screenOn) this.screenOn else screenOff
}

fun drainRates(samples: List<BatterySample>, now: Long): DrainRates =
  DrainRates(drainRate(samples, screenOn = true, now), drainRate(samples, screenOn = false, now))

/**
 * Drain in percent per hour over the last six hours, split by screen state. Each
 * sample accounts for the time up to the next one, so time in the other screen
 * state or on the charger never counts.
 */
fun drainRate(samples: List<BatterySample>, screenOn: Boolean, now: Long): Float? {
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
  if (hours < 0.15f) return null
  return (drop / hours).coerceIn(0f, 60f)
}

/** Time left on battery, from measured drain or live current. */
fun estimateRemaining(rates: DrainRates, reading: BatteryReading): Long? {
  val level = reading.level ?: return null
  if (reading.isPlugged) return null
  val rate = rates.of(reading.screenOn)
  if (rate != null && rate > 0.2f) return (level / rate * HOUR).toLong()
  val current = abs(reading.currentMa ?: return null)
  val capacity = reading.capacityMah ?: return null
  if (current < 20) return null
  return ((capacity * level / 100f) / current * HOUR).toLong()
}

fun estimateToFull(reading: BatteryReading): Long? {
  val level = reading.level ?: return null
  if (!reading.isPlugged || level >= 100) return null
  val current = abs(reading.currentMa ?: return null)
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
