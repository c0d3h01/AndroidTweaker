package com.c0d3h01.androidtweaker.domain.battery.meter

import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val HOUR_MS = 3_600_000.0
private const val CURRENT_WINDOW_MS = 60_000L
private const val COUNTER_WINDOW_MS = 6 * 3_600_000L

/** With the screen on, a longer gap means that nobody was reading. */
private const val WATCHED_GAP_MS = 5 * 60_000L
private const val SEGMENT_MS = 10 * 60_000L

/** A few readings, so that the spike of opening the app doesn't decide alone. */
private const val MIN_SAMPLES = 3
private const val MIN_SPAN_MS = 1_400L
private const val MIN_COUNTED_MS = 60_000L

/** One third off is no measurement. */
private const val MAX_COUNT_ERROR = 0.34

/** The counter moves back a little when the gauge corrects itself; more means charging. */
private const val JITTER_UAH = 20_000L

/** Raw battery values exactly as Android or the kernel gave them; null is "not supported". */
data class RawBattery(
  /** A clock that also counts sleep. */
  val elapsedMs: Long,
  val level: Int?,
  val status: BatteryStatus,
  val plugged: Plugged,
  val screenOn: Boolean,
  val currentNow: Long? = null,
  val currentSysfs: List<Long> = emptyList(),
  val currentAverage: Long? = null,
  val counter: Long? = null,
  val designMah: Int? = null,
  val fullMah: Int? = null,
)

data class Metered(val currentMa: Int?, val chargeCounterUah: Long?, val live: LiveMeasure)

/**
 * Turns the battery values any app may read into comparable ones. It learns the unit and
 * sign of the phone's current, then measures drain in two ways: from the average current,
 * which takes seconds, and from the charge counter, which takes minutes but misses nothing
 * between two readings. No result is better than the phone's own fuel gauge.
 */
class BatteryMeter {
  private class Tick(val at: Long, val counter: Long?, val unplugged: Boolean, val screenOn: Boolean)
  private class Segment(val screenOn: Boolean, val start: Long, var end: Long, var usedUah: Long)
  private data class State(val plugged: Boolean, val charging: Boolean, val screenOn: Boolean)

  private val nowScale = CurrentScale()
  private val sysfsScale = CurrentScale()
  private val averageScale = CurrentScale()

  /** Whether this phone reports a draining battery as negative, as it should. */
  private var drainIsNegative: Boolean? = null
  private var against = 0

  private val currents = ArrayDeque<Pair<Long, Double>>()
  private var state: State? = null
  private var corrections = 0

  private val segments = ArrayDeque<Segment>()
  private var last: Tick? = null
  private var stepUah: Long? = null

  private var measuredMah: Int? = null
  private var measuredAtLevel = 0

  @Synchronized
  fun add(raw: RawBattery): Metered {
    val unplugged = raw.plugged == Plugged.NONE
    val charging = raw.status == BatteryStatus.CHARGING
    val current = current(raw, unplugged, charging)
    val counter = raw.counter?.let { counterUah(it, raw.level) }
    remember(current, raw.elapsedMs, State(!unplugged, charging, raw.screenOn))
    learnCapacity(counter, raw)
    count(Tick(raw.elapsedMs, counter, unplugged, raw.screenOn))

    val capacity = (measuredMah.takeIf { measuredAtLevel >= HEALTH_LEVEL } ?: raw.fullMah ?: measuredMah ?: raw.designMah)?.takeIf { it > 0 }
    val average = currents.map { it.second }.takeIf { it.isNotEmpty() }?.average()
    val steady = currents.size >= MIN_SAMPLES && currents.last().first - currents.first().first >= MIN_SPAN_MS
    val step = stepUah
    return Metered(
      currentMa = current?.roundToInt(),
      chargeCounterUah = counter,
      live = LiveMeasure(
        averageMa = average?.roundToInt(),
        nowPerHour = if (unplugged && raw.screenOn && steady && average != null && capacity != null) {
          (-average / capacity * 100).toFloat().takeIf { it > 0f }
        } else null,
        screenOn = capacity?.let { counted(screenOn = true, it) },
        screenOff = capacity?.let { counted(screenOn = false, it) },
        capacityMah = measuredMah,
        // Some phones only multiply the level with the design capacity. That says nothing about wear.
        capacityForHealth = measuredAtLevel >= HEALTH_LEVEL && step != null && measuredMah.let { it != null && step < it * 5L },
      ),
    )
  }

  private fun current(raw: RawBattery, unplugged: Boolean, charging: Boolean): Double? {
    val busy = (unplugged && raw.screenOn) || (charging && (raw.level ?: 100) < 90)
    val candidates = listOfNotNull(nowScale.toMa(raw.currentNow, busy)) +
      raw.currentSysfs.mapNotNull { sysfsScale.toMa(it, busy) } +
      listOfNotNull(averageScale.toMa(raw.currentAverage, busy))
    // Many phones answer zero for what they don't measure.
    val ma = candidates.firstOrNull { it != 0.0 }
      ?: return candidates.firstOrNull()?.takeIf { !unplugged && !charging }
    if (unplugged) {
      val negative = ma < 0
      if (drainIsNegative != null && negative != drainIsNegative && ++against < SURE_AFTER) {
        // Just after unplugging, the gauge still shows the charger's current.
        return null
      }
      drainIsNegative = negative
      against = 0
      return -abs(ma)
    }
    return when (drainIsNegative) {
      // A weak charger can really lose against a busy phone.
      true -> ma
      false -> if (charging) abs(ma) else -ma
      null -> if (charging) abs(ma) else ma
    }
  }

  private fun remember(current: Double?, at: Long, now: State) {
    val fixed = nowScale.corrections + sysfsScale.corrections + averageScale.corrections
    if (now != state || fixed != corrections) currents.clear()
    state = now
    corrections = fixed
    if (current != null) currents += at to current
    while (currents.isNotEmpty() && at - currents.first().first > CURRENT_WINDOW_MS) currents.removeFirst()
  }

  /** The level is a whole percent, so the higher it is, the less its rounding matters. */
  private fun learnCapacity(counter: Long?, raw: RawBattery) {
    val level = raw.level ?: return
    // Near full, phones keep showing 100% while the charge already falls.
    val trust = if (level > 95) 20 else level
    if (counter == null || level !in 20..100 || trust < measuredAtLevel) return
    val full = (counter / 10.0 / level).roundToInt()
    val expected = raw.designMah ?: raw.fullMah
    val plausible = if (expected != null) full.toFloat() / expected in 0.4f..1.3f else full in 1_000..20_000
    if (!plausible) return
    measuredMah = full
    measuredAtLevel = trust
  }

  private fun count(tick: Tick) {
    val from = last
    last = tick
    while (segments.isNotEmpty() && tick.at - segments.first().end > COUNTER_WINDOW_MS) segments.removeFirst()
    if (from?.counter == null || tick.counter == null || !from.unplugged || !tick.unplugged) return
    val gap = tick.at - from.at
    val used = from.counter - tick.counter
    if (gap <= 0 || (from.screenOn && gap > WATCHED_GAP_MS)) return
    // Charged in between, or the gauge jumped: more than 10 A for that long.
    if (used < -JITTER_UAH || used > 200_000 + gap / HOUR_MS * 10_000_000) return
    if (used != 0L) stepUah = minOf(stepUah ?: Long.MAX_VALUE, abs(used))
    val open = segments.lastOrNull()
    if (open != null && open.screenOn == from.screenOn && open.end == from.at && open.end - open.start < SEGMENT_MS) {
      open.end = tick.at
      open.usedUah += used
    } else {
      segments += Segment(from.screenOn, from.at, tick.at, used)
    }
  }

  private fun counted(screenOn: Boolean, capacityMah: Int): CountedDrain? {
    var ms = 0L
    var used = 0L
    var stretches = 0
    var end = Long.MIN_VALUE
    for (segment in segments) {
      if (segment.screenOn != screenOn) continue
      ms += segment.end - segment.start
      used += segment.usedUah
      if (segment.start != end) stretches++
      end = segment.end
    }
    val step = stepUah ?: return null
    if (ms < MIN_COUNTED_MS || used <= 0) return null
    // Each stretch can start and end between two steps of the counter.
    val error = step * sqrt(stretches.toDouble()) / used
    if (error > MAX_COUNT_ERROR) return null
    return CountedDrain((used / 10.0 / capacityMah / (ms / HOUR_MS)).toFloat(), error.toFloat(), ms)
  }

  private companion object {
    /** From here on, one percent of rounding is at most 2.5% of the capacity. */
    const val HEALTH_LEVEL = 40

    /** So many readings in a row overrule the sign learned before. */
    const val SURE_AFTER = 4
  }
}

/** Documented as µAh; some phones report mAh. Null when it can't be the charge of a battery. */
internal fun counterUah(raw: Long, level: Int?): Long? = when {
  raw <= 0 -> null
  // As µAh this would be an empty battery.
  raw < 20_000 && (level ?: 0) >= 2 -> raw * 1_000
  raw > 30_000_000 -> null
  else -> raw
}
