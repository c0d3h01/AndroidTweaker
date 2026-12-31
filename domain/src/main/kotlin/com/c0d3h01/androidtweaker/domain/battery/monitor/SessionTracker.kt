package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
private data class Clock(val elapsedMs: Long, val deepSleepMs: Long, val nowMs: Long)

@Serializable
private data class Track(val state: JsonElement, val reading: BatteryReading, val clock: Clock)

@Serializable
private data class Tracked(val state: JsonElement, val completed: List<BatterySession>, val startedCharge: Boolean)

@Serializable
private data class Current(val state: JsonElement, val reading: BatteryReading)

/**
 * Keeps the charge or discharge that is going on between readings. What it means is
 * worked out in Rust, in `measure/src/monitor.rs`. Clock values are supplied by the caller.
 */
class SessionTracker {
  private var state: JsonElement = JsonObject(emptyMap())

  var startedCharge: Boolean = false
    private set

  /** Returns the sessions that this reading ends. */
  fun onReading(reading: BatteryReading, elapsedMs: Long, deepSleepMs: Long, nowMs: Long = reading.at): List<BatterySession> {
    val next: Tracked = Track(state, reading, Clock(elapsedMs, deepSleepMs, nowMs)).asked("track")
    state = next.state
    startedCharge = next.startedCharge
    return next.completed
  }

  /** The session that is still going on, as it would be saved if it ended with [reading]. */
  fun current(reading: BatteryReading): BatterySession? = Current(state, reading).asked("currentSession")
}
