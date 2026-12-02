package com.c0d3h01.androidtweaker.domain.battery.analysis

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import kotlin.math.abs

private const val HOUR = 3_600_000L

/** Drain in percent per hour over the last six hours, split by screen state. */
fun drainRate(samples: List<BatterySample>, screenOn: Boolean, now: Long): Float? {
  val points = samples.filter {
    !it.charging && it.screenOn == screenOn && it.level in 0..100 && now - it.at <= 6 * HOUR
  }
  if (points.size < 3) return null
  val first = points.first()
  val last = points.last()
  val hours = (last.at - first.at) / HOUR.toFloat()
  if (hours < 0.15f) return null
  val delta = first.level - last.level
  if (delta < 0) return null
  return (delta / hours).coerceIn(0f, 60f)
}

/** Time left on battery, from measured drain or live current. */
fun estimateRemaining(samples: List<BatterySample>, reading: BatteryReading, now: Long): Long? {
  val level = reading.level ?: return null
  if (reading.isPlugged) return null
  val rate = drainRate(samples, reading.screenOn, now)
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

fun overnightDrain(samples: List<BatterySample>, now: Long): OvernightDrain? {
  val points = samples.filter { it.at >= now - 9 * HOUR && !it.charging }
  if (points.size < 3) return null
  val first = points.first()
  val last = points.last()
  val duration = last.at - first.at
  if (duration < 2 * HOUR) return null
  if (first.level - last.level <= 0) return null
  return OvernightDrain(first.level, last.level, duration)
}
