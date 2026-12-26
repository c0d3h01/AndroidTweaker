package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings

const val CHARGE_CONTROL_INTERVAL_MS = 20_000L

/** Whether charging may have to stop now. Clearly below every limit, the engine needn't look. */
fun ChargingSettings.mayHold(level: Int?, tempC: Float?): Boolean =
  chargeBypass || (chargeLimit > 0 && (level == null || level >= chargeLimit - 1)) ||
    (tempFuse > 0 && (tempC == null || tempC >= tempFuse - 1))

/**
 * How long the monitor may sleep before the next reading, or null to wait for
 * the next broadcast. Screen-off without alarms costs nothing.
 */
fun monitorRefreshDelayMs(
  refreshSeconds: Int,
  screenOn: Boolean,
  plugged: Boolean,
  charging: Boolean,
  chargeControl: Boolean,
  needsIdleSample: Boolean,
): Long? {
  val activeDelay = refreshSeconds.coerceIn(15, 60) * 1_000L
  return when {
    plugged && chargeControl -> if (screenOn) minOf(activeDelay, CHARGE_CONTROL_INTERVAL_MS) else CHARGE_CONTROL_INTERVAL_MS
    screenOn -> activeDelay
    charging -> 30_000L
    needsIdleSample -> 5 * 60_000L
    else -> null
  }
}
