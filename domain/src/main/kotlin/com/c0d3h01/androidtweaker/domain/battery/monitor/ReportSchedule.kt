package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.temporal.WeekFields

/** Opportunistic report windows; markers make each report fire at most once per period. */
object ReportSchedule {
  fun overnightDue(settings: BatterySettings, now: LocalDateTime, lastDay: Long?): Long? {
    if (!settings.overnightReport || now.hour !in 6..10) return null
    val today = now.toLocalDate().toEpochDay()
    return today.takeIf { it != lastDay }
  }

  fun weeklyDue(settings: BatterySettings, now: LocalDateTime, lastWeek: String?): String? {
    if (!settings.weeklySummary || now.dayOfWeek != DayOfWeek.MONDAY || now.hour < 8) return null
    val date = now.toLocalDate()
    val week = "${date.get(WeekFields.ISO.weekBasedYear())}-${date.get(WeekFields.ISO.weekOfWeekBasedYear())}"
    return week.takeIf { it != lastWeek }
  }

  const val ANOMALY_COOLDOWN_MS = 6 * 3_600_000L
  const val ANOMALY_RATE = 8f
}

/** Once-per-period markers for opportunistic reports. */
@kotlinx.serialization.Serializable
data class ReportMarkers(val overnightDay: Long? = null, val weeklyWeek: String? = null)
