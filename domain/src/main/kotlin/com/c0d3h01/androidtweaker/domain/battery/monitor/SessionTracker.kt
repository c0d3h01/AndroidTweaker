package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.analysis.chargeQuality
import kotlin.math.abs
import kotlin.math.roundToInt

/** In-memory charge/discharge transitions. Clock values are supplied by the caller. */
class SessionTracker {
  private var charge: SessionBuilder? = null
  private var discharge: SessionBuilder? = null

  var startedCharge: Boolean = false
    private set

  fun onReading(reading: BatteryReading, elapsedMs: Long, deepSleepMs: Long, nowMs: Long = reading.at): List<BatterySession> {
    startedCharge = false
    val level = reading.level ?: return emptyList()
    val completed = mutableListOf<BatterySession>()

    fun closeDischarge(chargingNow: Boolean) {
      discharge?.let {
        it.update(reading, chargingNow, elapsedMs, deepSleepMs)
        it.finish(level, charging = false, nowMs)?.let(completed::add)
      }
      discharge = null
    }

    when {
      reading.isCharging || (reading.isPlugged && reading.status == BatteryStatus.FULL) -> {
        val current = charge
        if (current == null) {
          charge = SessionBuilder(reading, true, elapsedMs, deepSleepMs)
          startedCharge = true
        } else {
          current.update(reading, reading.isCharging, elapsedMs, deepSleepMs)
        }
        closeDischarge(reading.isCharging)
      }
      reading.isPlugged -> {
        closeDischarge(false)
        charge?.update(reading, false, elapsedMs, deepSleepMs)
      }
      else -> {
        charge?.let {
          it.update(reading, false, elapsedMs, deepSleepMs)
          it.finish(level, charging = true, nowMs)?.let(completed::add)
        }
        charge = null
        val current = discharge
        if (current == null) {
          discharge = SessionBuilder(reading, false, elapsedMs, deepSleepMs)
        } else {
          current.update(reading, reading.isCharging, elapsedMs, deepSleepMs)
        }
      }
    }
    return completed
  }

  /** The session that is still going on, as it would be saved if it ended with [reading]. */
  fun current(reading: BatteryReading): BatterySession? =
    reading.level?.let { (charge ?: discharge)?.finish(it, charging = charge != null, reading.at) }
}

/** Accumulates a charge or discharge session across monitor ticks. */
private class SessionBuilder(
  private val first: BatteryReading,
  private val charging: Boolean,
  elapsedMs: Long,
  deepSleepMs: Long,
) {
  private val start = first.at
  private val startLevel = first.level ?: 0
  private var peakPowerW = first.powerW ?: 0f
  private var peakTempC: Float? = first.tempC
  private var addedMah = 0f
  private val startCounter = first.chargeCounterUah
  private var lastCounter = first.chargeCounterUah
  private var lastTick = elapsedMs
  private var lastDeep = deepSleepMs
  private var screenOnMs = 0L
  private var screenOffMs = 0L
  private var deepSleepMs = 0L
  private var lastCurrentMa = first.currentMa
  private var lastScreenOn = first.screenOn

  fun update(next: BatteryReading, chargingNow: Boolean, now: Long, deep: Long) {
    val dt = (now - lastTick).coerceAtLeast(0)
    val powerDt = dt.coerceAtMost(120_000)
    lastTick = now
    deepSleepMs += (deep - lastDeep).coerceAtLeast(0)
    lastDeep = deep
    if (lastScreenOn) screenOnMs += dt else screenOffMs += dt
    lastScreenOn = next.screenOn
    if (charging && chargingNow) {
      val ma = abs(next.currentMa ?: lastCurrentMa ?: 0)
      if (ma > 0) addedMah += ma * powerDt / 3_600_000f
    }
    lastCounter = next.chargeCounterUah
    lastCurrentMa = next.currentMa
    peakPowerW = maxOf(peakPowerW, next.powerW ?: 0f)
    next.tempC?.let { peakTempC = maxOf(peakTempC ?: it, it) }
  }

  fun finish(endLevel: Int, charging: Boolean, end: Long): BatterySession? {
    if (end - start < 45_000) return null
    val delta = (endLevel - startLevel).coerceAtLeast(0)
    val startC = startCounter
    val lastC = lastCounter
    val counterMah = if (startC != null && lastC != null) (lastC - startC) / 1000f else 0f
    val added = counterMah.takeIf { it > 0f } ?: addedMah
    val capacity = if (charging && delta >= 15 && added > 0) (added / delta * 100f).roundToInt() else null
    return BatterySession(
      start = start,
      end = end,
      charging = charging,
      startLevel = startLevel,
      endLevel = endLevel,
      addedMah = added.roundToInt().coerceAtLeast(0),
      peakPowerW = peakPowerW,
      peakTempC = peakTempC,
      charger = first.plugged,
      quality = if (charging) chargeQuality(startLevel, endLevel, peakTempC, peakPowerW) else 0,
      capacityMah = capacity?.takeIf { it in 500..20_000 },
      screenOnMs = screenOnMs,
      screenOffMs = screenOffMs,
      deepSleepMs = deepSleepMs,
    )
  }
}
