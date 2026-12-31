package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** A notification request; rendering text is the presentation layer's job. */
@Serializable
sealed interface BatteryAlert {
  val key: String

  @Serializable @SerialName("full")
  data class Full(val level: Int) : BatteryAlert { override val key get() = "full" }

  @Serializable @SerialName("low")
  data class Low(val level: Int) : BatteryAlert { override val key get() = "low" }

  @Serializable @SerialName("level")
  data class LevelReached(val threshold: Int, val level: Int, val rising: Boolean) : BatteryAlert {
    override val key get() = "level"
  }

  @Serializable @SerialName("highTemp")
  data class Hot(val tempC: Float, val threshold: Int) : BatteryAlert { override val key get() = "highTemp" }

  @Serializable @SerialName("lowTemp")
  data class Cold(val tempC: Float, val threshold: Int) : BatteryAlert { override val key get() = "lowTemp" }

  @Serializable @SerialName("anomaly")
  data class Anomaly(val ratePerHour: Float) : BatteryAlert { override val key get() = "anomaly" }
}

@Serializable
private data class LevelChange(val state: JsonElement, val level: Int?, val before: Int?)

@Serializable
private data class Check(val state: JsonElement, val reading: BatteryReading, val before: Int?, val settings: BatterySettings, val now: Long)

@Serializable
private data class Checked(val state: JsonElement, val alerts: List<BatteryAlert>)

/** Remembers which alarms went off. When they do is decided in Rust, in `measure/src/monitor.rs`. */
class BatteryAlertPolicy {
  private var state: JsonElement = JsonObject(emptyMap())

  fun onChargeStarted() {
    state = state.asked("alarmsCharge")
  }

  fun onLevelChange(reading: BatteryReading, previous: BatteryReading?) {
    state = LevelChange(state, reading.level, previous?.level).asked("alarmsLevel")
  }

  fun evaluate(reading: BatteryReading, previous: BatteryReading?, settings: BatterySettings, now: Long): List<BatteryAlert> {
    val checked: Checked = Check(state, reading, previous?.level, settings, now).asked("alarms")
    state = checked.state
    return checked.alerts
  }
}
