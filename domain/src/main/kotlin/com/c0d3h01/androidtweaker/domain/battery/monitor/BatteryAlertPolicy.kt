package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import kotlin.math.abs

/** A notification request; rendering text is the presentation layer's job. */
sealed interface BatteryAlert {
  val key: String

  data class Full(val level: Int) : BatteryAlert { override val key = "full" }
  data class Low(val level: Int) : BatteryAlert { override val key = "low" }
  data class LevelReached(val threshold: Int, val level: Int, val rising: Boolean) : BatteryAlert {
    override val key = "level"
  }
  data class Hot(val tempC: Float, val threshold: Int) : BatteryAlert { override val key = "highTemp" }
  data class Cold(val tempC: Float, val threshold: Int) : BatteryAlert { override val key = "lowTemp" }
  data class Anomaly(val ratePerHour: Float) : BatteryAlert { override val key = "anomaly" }
}

/** Pure threshold and latch policy with explicitly supplied time. */
class BatteryAlertPolicy {
  private val lastAlarmAt = mutableMapOf<String, Long>()
  private var fullNotified = false
  private var lowNotified = false
  private var levelNotified: Int? = null

  fun onChargeStarted() {
    fullNotified = false
  }

  fun onLevelChange(reading: BatteryReading, previous: BatteryReading?) {
    val level = reading.level ?: return
    if (previous?.level == level) return
    if (level > (previous?.level ?: level)) lowNotified = false
    if (level < 100) fullNotified = false
    levelNotified?.let { if (abs(level - it) >= 3) levelNotified = null }
  }

  fun evaluate(reading: BatteryReading, previous: BatteryReading?, settings: BatterySettings, now: Long): List<BatteryAlert> {
    val level = reading.level ?: return emptyList()
    val result = mutableListOf<BatteryAlert>()
    if (settings.notifyFull && !fullNotified &&
      (reading.status == BatteryStatus.FULL || (level >= 100 && reading.isPlugged))
    ) {
      fullNotified = true
      result += BatteryAlert.Full(level)
    }
    if (settings.notifyLow && !lowNotified && !reading.isPlugged && level <= settings.lowLevel) {
      lowNotified = true
      result += BatteryAlert.Low(level)
    }
    val before = previous?.level
    if (settings.notifyLevel && levelNotified == null && before != null) {
      val crossedUp = reading.isPlugged && before < settings.levelAlarm && level >= settings.levelAlarm
      val crossedDown = !reading.isPlugged && before > settings.levelAlarm && level <= settings.levelAlarm
      if (crossedUp || crossedDown) {
        levelNotified = level
        result += BatteryAlert.LevelReached(settings.levelAlarm, level, rising = crossedUp)
      }
    }
    val temp = reading.tempC
    if (settings.notifyHighTemp && temp != null && temp >= settings.highTempC && throttle("highTemp", now)) {
      result += BatteryAlert.Hot(temp, settings.highTempC)
    }
    if (settings.notifyLowTemp && temp != null && temp <= settings.lowTempC && throttle("lowTemp", now)) {
      result += BatteryAlert.Cold(temp, settings.lowTempC)
    }
    return result
  }

  private fun throttle(key: String, now: Long): Boolean {
    if (now - (lastAlarmAt[key] ?: 0) < 30 * 60_000L) return false
    lastAlarmAt[key] = now
    return true
  }
}
