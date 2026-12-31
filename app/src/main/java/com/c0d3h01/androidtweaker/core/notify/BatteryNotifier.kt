package com.c0d3h01.androidtweaker.core.notify

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import com.c0d3h01.androidtweaker.BatteryMonitorService
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatterySummary
import com.c0d3h01.androidtweaker.domain.battery.StatusIconStyle
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.OvernightDrain
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.battery.analysis.qualityTier
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.domain.battery.monitor.BatteryAlert
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/** Renders monitor, alarm and report notifications; policies decide when. */
@Singleton
class BatteryNotifier @Inject constructor(@param:ApplicationContext private val context: Context) {
  private val manager get() = context.getSystemService(NotificationManager::class.java)

  fun alert(alert: BatteryAlert) {
    val (title, body) = when (alert) {
      is BatteryAlert.Full -> s(R.string.alert_full_title) to s(R.string.alert_full_body, alert.level)
      is BatteryAlert.Low -> s(R.string.alert_low_title) to s(R.string.alert_low_body, alert.level)
      is BatteryAlert.LevelReached -> if (alert.rising) {
        s(R.string.alert_level_up_title, alert.threshold) to s(R.string.alert_level_up_body)
      } else {
        s(R.string.alert_level_down_title, alert.threshold) to s(R.string.alert_level_down_body, alert.level)
      }
      is BatteryAlert.Hot -> s(R.string.alert_hot_title) to s(R.string.alert_hot_body, formatTemp(alert.tempC), alert.threshold)
      is BatteryAlert.Cold -> s(R.string.alert_cold_title) to s(R.string.alert_cold_body, formatTemp(alert.tempC), alert.threshold)
      is BatteryAlert.Anomaly -> s(R.string.alert_anomaly_title) to
        s(R.string.alert_anomaly_body, String.format(Locale.US, "%.1f", alert.ratePerHour))
    }
    alarm(alert.key, title, body)
  }

  fun alarm(key: String, title: String, body: String) {
    val notification = Notification.Builder(context, NotificationChannels.ALARMS)
      .setSmallIcon(R.drawable.ic_stat_battery)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(Notification.BigTextStyle().bigText(body))
      .setContentIntent(NotificationChannels.open(context, DeepLink.BATTERY))
      .setAutoCancel(true)
      .setCategory(Notification.CATEGORY_ALARM)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .build()
    runCatching { manager?.notify(NotificationChannels.ID_ALARM_BASE + (key.hashCode() and 0xFF), notification) }
  }

  fun chargingSummary(session: BatterySession) {
    val delta = (session.endLevel - session.startLevel).coerceAtLeast(0)
    val rate = if (session.durationMs > 0) delta / (session.durationMs / 3_600_000f) else 0f
    val quality = if (session.quality > 0) {
      " · " + s(R.string.report_quality, session.quality, s(qualityTier(session.quality).label))
    } else ""
    report(
      "charging-summary",
      s(R.string.report_charged_title, session.startLevel, session.endLevel, formatDuration(session.durationMs)),
      s(R.string.report_charged_short),
      "+$delta% · ${formatMah(session.addedMah)} · ${String.format(Locale.US, "%.0f", rate)}%/h\n" +
        s(R.string.report_charged_peaks, formatPower(session.peakPowerW), formatTemp(session.peakTempC)) + quality,
    )
  }

  fun overnight(drain: OvernightDrain) = report(
    "overnight",
    s(R.string.report_overnight_title),
    s(R.string.report_overnight_body, drain.drop, String.format(Locale.US, "%.1f", drain.ratePerHour)),
    s(R.string.report_overnight_big, drain.fromLevel, drain.toLevel, formatDuration(drain.durationMs)),
  )

  fun weekly(week: BatterySummary) {
    if (week.chargeCount == 0 && week.drainPercent == 0) return
    report(
      "weekly",
      s(R.string.report_weekly_title),
      s(R.string.report_weekly_body, week.drainPercent, week.chargeCount),
      s(R.string.report_weekly_big, formatMah(week.addedMah), formatDuration(week.screenOnMs), formatDuration(week.deepSleepMs)),
    )
  }

  private fun report(key: String, title: String, body: String, big: String) {
    val notification = Notification.Builder(context, NotificationChannels.REPORTS)
      .setSmallIcon(R.drawable.ic_stat_battery)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(Notification.BigTextStyle().bigText(big))
      .setContentIntent(NotificationChannels.open(context, DeepLink.BATTERY))
      .setAutoCancel(true)
      .setCategory(Notification.CATEGORY_STATUS)
      .build()
    runCatching { manager?.notify(NotificationChannels.ID_REPORT_BASE + (key.hashCode() and 0xFF), notification) }
  }

  fun monitorBuilder(): Notification.Builder =
    Notification.Builder(context, NotificationChannels.MONITOR)
      .setContentIntent(NotificationChannels.open(context, DeepLink.BATTERY))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .setCategory(Notification.CATEGORY_SERVICE)
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .addAction(
        Notification.Action.Builder(
          Icon.createWithResource(context, R.drawable.ic_stat_battery),
          s(R.string.monitor_pause),
          PendingIntent.getService(
            context, 1,
            Intent(context, BatteryMonitorService::class.java).setAction(BatteryMonitorService.ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          ),
        ).build(),
      )
      .apply { if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE) }

  fun starting(): Notification =
    monitorBuilder().setSmallIcon(R.drawable.ic_stat_battery).setContentTitle(s(R.string.monitor_starting)).build()

  /** Closed it shows one line; opened, everything that this phone reports. */
  fun monitor(reading: BatteryReading, icon: StatusIconStyle, drain: DrainRates, session: BatterySession?): Notification {
    val level = reading.level
    val shown = drain.refinedBy(reading.live)
    val status = s(reading.statusLabel)
    val power = reading.powerW?.let(::formatPower)
    val temp = reading.tempC?.let(::formatTemp)
    val time = when {
      reading.isFull -> s(R.string.status_full)
      reading.isCharging -> estimateToFull(reading)?.let { s(R.string.time_to_full, formatDuration(it)) } ?: s(R.string.measuring_charge)
      reading.isPlugged -> s(R.string.plugged_not_charging)
      else -> estimateRemaining(drain, reading)?.let { s(R.string.time_left, formatDuration(it)) } ?: s(R.string.measuring_drain)
    }
    val details = listOf(
      time,
      line(
        power, reading.currentMa?.let(::formatCurrent), reading.voltageMv?.let(::formatVoltage), temp,
        if (reading.isPlugged) s(reading.plugged.label) else null,
      ),
      line(
        reading.chargeCounterUah?.let { s(R.string.monitor_charge_now, formatMah((it / 1000).toInt())) },
        reading.cycles?.takeIf { it > 0 }?.let { s(R.string.monitor_cycles, it) },
      ),
      if (reading.isPlugged) "" else line(
        shown.screenOn?.let { s(R.string.monitor_drain_on, rate(it, shown.screenOnRough)) },
        shown.screenOff?.let { s(R.string.monitor_drain_off, rate(it, shown.screenOffRough)) },
      ),
      session?.let(::sessionLine).orEmpty(),
    )
    return monitorBuilder()
      .setContentTitle(level?.let { "$it% · $status" } ?: status)
      .setContentText(line(time, power, temp))
      .setStyle(Notification.BigTextStyle().bigText(details.filter(String::isNotEmpty).joinToString("\n")))
      .apply { if (icon == StatusIconStyle.OFF) setSmallIcon(R.drawable.ic_stat_battery) else setSmallIcon(statusIcon(icon, level, reading.tempC)) }
      .build()
  }

  private fun sessionLine(session: BatterySession): String {
    val change = "${if (session.levelDelta < 0) "−" else if (session.levelDelta > 0) "+" else ""}${abs(session.levelDelta)}%"
    val parts = if (session.charging) {
      listOf(
        session.addedMah.takeIf { it > 0 }?.let { s(R.string.monitor_added, formatMah(it)) },
        s(R.string.monitor_peak, listOfNotNull(session.peakPowerW.takeIf { it > 0f }?.let(::formatPower), session.peakTempC?.let(::formatTemp)).joinToString(", "))
          .takeIf { session.peakPowerW > 0f || session.peakTempC != null },
      )
    } else {
      listOf(
        s(R.string.monitor_screen_on, formatDuration(session.screenOnMs)),
        s(R.string.monitor_deep_sleep, formatDuration(session.deepSleepMs)),
      )
    }
    return s(R.string.monitor_session, formatDuration(session.durationMs), line(change, *parts.toTypedArray()))
  }

  private fun line(vararg parts: String?) = parts.filterNotNull().joinToString(" · ")

  private fun rate(perHour: Float, rough: Boolean) = String.format(Locale.US, "%s%.1f", if (rough) "≈" else "", perHour)

  /** White-on-transparent status bar glyph with the live percentage. */
  private fun statusIcon(style: StatusIconStyle, level: Int?, tempC: Float?): Icon {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    val text = level?.toString() ?: "—"
    when (style) {
      StatusIconStyle.RING -> {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 8f
        paint.alpha = 90
        canvas.drawCircle(size / 2f, size / 2f, 40f, paint)
        paint.alpha = 255
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawArc(RectF(8f, 8f, 88f, 88f), -90f, 3.6f * (level ?: 0), false, paint)
        paint.style = Paint.Style.FILL
        paint.textSize = 38f
        canvas.drawText(text, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
      }
      StatusIconStyle.PERCENT_TEMP -> {
        paint.textSize = if (text.length <= 2) 60f else 48f
        canvas.drawText(text, size / 2f, 54f, paint)
        paint.textSize = 32f
        canvas.drawText(tempC?.let { "${it.toInt()}°" } ?: "", size / 2f, 92f, paint)
      }
      else -> {
        paint.textSize = if (text.length <= 2) 74f else 61f
        canvas.drawText(text, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
      }
    }
    return Icon.createWithBitmap(bitmap)
  }

  private fun s(id: Int, vararg args: Any) = context.getString(id, *args)
}
