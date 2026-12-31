package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.battery.meter.LiveMeasure
import kotlinx.serialization.Serializable

enum class Plugged { NONE, AC, USB, WIRELESS, DOCK }

enum class BatteryStatus { CHARGING, DISCHARGING, FULL, IDLE, UNKNOWN }

/** One live reading, normalised across the many ways Android reports battery data. */
data class BatteryReading(
  val at: Long,
  val level: Int?,
  val status: BatteryStatus,
  val plugged: Plugged,
  val currentMa: Int?,
  val voltageMv: Int?,
  val tempC: Float?,
  val chargeCounterUah: Long?,
  val designMah: Int?,
  val fullMah: Int?,
  val cycles: Int?,
  val health: String?,
  val screenOn: Boolean,
  /** Averages over the latest readings; null when this is a single one. */
  val live: LiveMeasure? = null,
  /** Android's own time until full, once it knows the charger. */
  val systemToFullMs: Long? = null,
) {
  val isPlugged: Boolean get() = plugged != Plugged.NONE
  val isCharging: Boolean get() = status == BatteryStatus.CHARGING
  val isFull: Boolean get() = status == BatteryStatus.FULL || (level == 100 && isPlugged)
  val powerW: Float? get() = batteryPowerWatts(currentMa, voltageMv)
  val capacityMah: Int? get() = fullMah?.takeIf { it > 0 } ?: live?.capacityMah ?: designMah?.takeIf { it > 0 }

  fun toSample(): BatterySample? = level?.let {
    BatterySample(at, it, tempC, currentMa, voltageMv, charging = isPlugged, screenOn = screenOn)
  }
}

/** Foreground app time for the current discharge, when Usage access is granted. */
data class AppUsage(
  val packageName: String,
  val label: String,
  val screenMs: Long,
  val share: Float,
)

@Serializable
data class BatterySession(
  val start: Long,
  val end: Long,
  val charging: Boolean,
  val startLevel: Int,
  val endLevel: Int,
  val addedMah: Int,
  val peakPowerW: Float,
  val peakTempC: Float?,
  val charger: Plugged,
  val quality: Int,
  val capacityMah: Int?,
  val screenOnMs: Long,
  val screenOffMs: Long,
  val deepSleepMs: Long,
) {
  val durationMs: Long get() = (end - start).coerceAtLeast(0)
  val levelDelta: Int get() = endLevel - startLevel
}

@Serializable
data class BatterySample(
  val at: Long,
  val level: Int,
  val tempC: Float?,
  val currentMa: Int?,
  val voltageMv: Int?,
  val charging: Boolean,
  val screenOn: Boolean,
)

@Serializable
data class ScreenStats(
  val screenOnMs: Long,
  val screenOffMs: Long,
  val awakeMs: Long,
  val deepSleepMs: Long,
)

@Serializable
data class BatterySummary(
  val chargeCount: Int,
  val addedMah: Int,
  val averageQuality: Int?,
  val screenOnMs: Long,
  val deepSleepMs: Long,
  val drainPercent: Int,
)

/** How the live percentage is drawn in the status bar. Stored by [code]. */
enum class StatusIconStyle(val code: Int) {
  OFF(0), PERCENT(1), PERCENT_TEMP(2), RING(3);

  companion object {
    fun fromCode(code: Int): StatusIconStyle = entries.firstOrNull { it.code == code } ?: PERCENT_TEMP
  }
}

/** Battery monitor configuration; every alarm can be disabled on its own. */
@Serializable
data class BatterySettings(
  val monitorEnabled: Boolean = false,
  val refreshSeconds: Int = 5,
  val iconStyle: Int = StatusIconStyle.PERCENT_TEMP.code,
  val notifyFull: Boolean = true,
  val notifyLow: Boolean = true,
  val lowLevel: Int = 15,
  val notifyLevel: Boolean = false,
  val levelAlarm: Int = 80,
  val notifyHighTemp: Boolean = true,
  val highTempC: Int = 45,
  val notifyLowTemp: Boolean = false,
  val lowTempC: Int = 5,
  val chargingSummary: Boolean = true,
  val overnightReport: Boolean = true,
  val weeklySummary: Boolean = true,
  val anomalyAlert: Boolean = false,
) {
  val icon: StatusIconStyle get() = StatusIconStyle.fromCode(iconStyle)

  /** Anything that needs a periodic wake while the screen is off. */
  val needsIdleSample: Boolean
    get() = notifyHighTemp || notifyLowTemp || overnightReport || weeklySummary || anomalyAlert

  fun sanitized(): BatterySettings = copy(
    refreshSeconds = refreshSeconds.coerceIn(2, 60),
    iconStyle = icon.code,
    lowLevel = lowLevel.coerceIn(2, 50),
    levelAlarm = levelAlarm.coerceIn(5, 100),
    highTempC = highTempC.coerceIn(35, 70),
    lowTempC = lowTempC.coerceIn(-20, 20),
  )
}
