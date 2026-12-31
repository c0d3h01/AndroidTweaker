package com.c0d3h01.androidtweaker.domain.battery.monitor

import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

@Serializable
private data class Today(val day: Long, val hour: Int, val overnightDay: Long?, val weeklyWeek: String?)

@Serializable
private data class Reports(val settings: BatterySettings, val today: Today)

/** Opportunistic report windows; markers make each report fire at most once per period. */
object ReportSchedule {
  /** The reports to send [now], by the period that they are for. */
  fun due(settings: BatterySettings, now: LocalDateTime, sent: ReportMarkers): ReportMarkers =
    Reports(settings, Today(now.toLocalDate().toEpochDay(), now.hour, sent.overnightDay, sent.weeklyWeek)).asked("reportsDue")

  const val ANOMALY_COOLDOWN_MS = 6 * 3_600_000L
  const val ANOMALY_RATE = 8f
}

/** Once-per-period markers for opportunistic reports. */
@Serializable
data class ReportMarkers(val overnightDay: Long? = null, val weeklyWeek: String? = null)
