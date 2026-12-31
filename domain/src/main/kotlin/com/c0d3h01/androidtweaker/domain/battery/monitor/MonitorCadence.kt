package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.measure.asked
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import kotlinx.serialization.Serializable

// The work is done in Rust, in `measure/src/monitor.rs`.

const val CHARGE_CONTROL_INTERVAL_MS = 20_000L

@Serializable
private data class Hold(val rules: ChargingSettings, val level: Int?, val tempC: Float?)

/** Whether charging may have to stop now. Clearly below every limit, the engine needn't look. */
fun ChargingSettings.mayHold(level: Int?, tempC: Float?): Boolean = Hold(this, level, tempC).asked("mayHold")

@Serializable
private data class Cadence(
  val refreshSeconds: Int, val screenOn: Boolean, val plugged: Boolean, val charging: Boolean, val chargeControl: Boolean, val needsIdleSample: Boolean,
)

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
): Long? = Cadence(refreshSeconds, screenOn, plugged, charging, chargeControl, needsIdleSample).asked("refreshDelay")
