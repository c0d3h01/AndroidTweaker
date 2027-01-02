package com.c0d3h01.androidtweaker.core.monitor

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.automation.ChargingAutomation
import com.c0d3h01.androidtweaker.core.automation.ScreenOffAutomation
import com.c0d3h01.androidtweaker.core.automation.SleepAutomation
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ReportMarkersStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.notify.BatteryNotifier
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.OVERNIGHT_WINDOW_MS
import com.c0d3h01.androidtweaker.domain.battery.analysis.overnightDrain
import com.c0d3h01.androidtweaker.domain.battery.analysis.summarySince
import com.c0d3h01.androidtweaker.domain.battery.monitor.BatteryAlert
import com.c0d3h01.androidtweaker.domain.battery.monitor.BatteryAlertPolicy
import com.c0d3h01.androidtweaker.domain.battery.monitor.ReportSchedule
import com.c0d3h01.androidtweaker.domain.battery.monitor.SessionTracker
import com.c0d3h01.androidtweaker.domain.battery.monitor.monitorRefreshDelayMs
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * What the battery monitor does at each reading: session tracking, charging summaries,
 * alarms, reports, the notification and widget, and the automation.
 * Not a singleton: what it remembers ends with the service that runs it.
 */
class BatteryMonitor @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val launcher: MonitorLauncher,
  private val markers: ReportMarkersStore,
  private val tuning: TuningStore,
  private val history: BatteryHistoryRepository,
  private val reader: BatteryReader,
  private val notifier: BatteryNotifier,
  private val access: ShellAccess,
  private val charging: ChargingAutomation,
  private val screenOff: ScreenOffAutomation,
  private val sleep: SleepAutomation,
  private val smart: SmartSwitching,
  private val autoProfiles: AutoProfileStore,
  private val ledger: DeviceLedger,
  private val widgets: WidgetPainter,
) {
  private val sessions = SessionTracker()
  private val alerts = BatteryAlertPolicy()
  private var lastReading: BatteryReading? = null
  private var lastSampleAt: Long? = null
  private var lastPublishedAt = 0L
  private var published: Pair<BatteryReading, Int>? = null
  private var automationRetryAt = 0L
  /** When Smart switching wants to look again, on the clock that counts sleep. */
  var smartAt: Long? = null
    private set
  private var lastAnomalyAt = 0L

  /** Reads the battery and does all that follows from it. Returns the time until the next reading, or null to wait for a change. */
  suspend fun tick(settings: BatterySettings): Long? {
    smartAt = null
    val reading = reader.read()
    currentCoroutineContext().ensureActive()
    val previous = lastReading
    val now = System.currentTimeMillis()

    sessions.onReading(reading, SystemClock.elapsedRealtime(), BatteryReader.deepSleepNow(), now).forEach { session ->
      history.addSession(session)
      if (session.charging && settings.chargingSummary && session.durationMs >= 2 * 60_000 &&
        session.endLevel - session.startLevel >= 2
      ) notifier.chargingSummary(session)
    }
    if (sessions.startedCharge) alerts.onChargeStarted()
    alerts.onLevelChange(reading, previous)

    val edge = previous == null || previous.screenOn != reading.screenOn || previous.plugged != reading.plugged
    val elapsed = SystemClock.elapsedRealtime()
    if (edge || lastSampleAt?.let { elapsed - it >= 55_000L } != false) {
      reading.toSample()?.let {
        lastSampleAt = elapsed
        history.addSample(it)
      }
    }
    alerts.evaluate(reading, previous, settings, now).forEach(notifier::alert)
    reports(reading, settings, now)
    lastReading = reading

    val features = tuning.current()
    val holdConnected = reading.isPlugged || (features.charging.active && charging.ownsHold())
    val chargeControl = features.charging.active && holdConnected && access.current(requireRoot = true) != null
    val next = monitorRefreshDelayMs(
      settings.refreshSeconds, reading.screenOn, holdConnected, reading.isCharging, chargeControl, settings.needsIdleSample,
    )
    publish(reading, settings, next, now)

    automate {
      // Reconnect a granted root session that ended, but only when automation needs it.
      val smartOn = autoProfiles.current().enabled
      if (features.charging.active || features.screenAutomation || charging.ownsHold() || smartOn || sleep.active() || ledger.current().pending) access.restore()
      charging.tick(reading, previous, features)
      screenOff.tick(reading, previous, features)
      runSmart(reading)
      sleep.tick(reading, previous)
    }
    return next
  }

  /** Looks only at the app on screen. False before the first [tick]. */
  suspend fun watchApp(): Boolean {
    val reading = lastReading ?: return false
    smartAt = null
    automate { runSmart(reading) }
    return true
  }

  private suspend fun runSmart(reading: BatteryReading) {
    smartAt = smart.tick(reading)?.let { SystemClock.elapsedRealtime() + it }
  }

  /** A failure here pauses the automation for a minute, never the monitor. */
  private suspend fun automate(work: suspend () -> Unit) {
    if (SystemClock.elapsedRealtime() < automationRetryAt) return
    try {
      work()
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (failure: Exception) {
      Log.w(TAG, "Optional battery automation failed", failure)
      automationRetryAt = SystemClock.elapsedRealtime() + 60_000L
      smartAt = automationRetryAt
    }
  }

  private suspend fun reports(reading: BatteryReading, settings: BatterySettings, now: Long) {
    val due = ReportSchedule.due(settings, LocalDateTime.now(), markers.current())
    due.overnightDay?.let { day ->
      markers.update { it.copy(overnightDay = day) }
      overnightDrain(history.samplesSince(now - OVERNIGHT_WINDOW_MS), now)?.let(notifier::overnight)
    }
    due.weeklyWeek?.let { week ->
      markers.update { it.copy(weeklyWeek = week) }
      notifier.weekly(summarySince(history.sessionsNow(), now - 7 * 24 * 3_600_000L))
    }
    if (settings.anomalyAlert && !reading.isPlugged && !reading.screenOn && now - lastAnomalyAt >= ReportSchedule.ANOMALY_COOLDOWN_MS) {
      val drain = history.drainNow(now).refinedBy(reading.live)
      // A first estimate must not raise an alarm.
      val rate = drain.screenOff?.takeUnless { drain.screenOffRough } ?: 0f
      if (rate >= ReportSchedule.ANOMALY_RATE) {
        lastAnomalyAt = now
        notifier.alert(BatteryAlert.Anomaly(rate))
      }
    }
  }

  private suspend fun publish(reading: BatteryReading, settings: BatterySettings, next: Long?, now: Long) {
    val elapsed = SystemClock.elapsedRealtime()
    val last = published
    if (last != null && last.first.level == reading.level && last.first.status == reading.status &&
      last.first.plugged == reading.plugged && last.first.screenOn == reading.screenOn &&
      last.second == settings.iconStyle && elapsed - lastPublishedAt < (next ?: 60_000L)
    ) return
    val drain = if (reading.isPlugged) DrainRates() else history.drainNow(now)
    val notification = notifier.monitor(reading, settings.icon, drain, sessions.current(reading))
    withContext(Dispatchers.Main.immediate) {
      if (launcher.status.value == MonitorStatus.RUNNING) {
        context.getSystemService(NotificationManager::class.java)?.notify(NotificationChannels.ID_MONITOR, notification)
      }
    }
    if (launcher.status.value == MonitorStatus.RUNNING) widgets.battery(reading)
    published = reading to settings.iconStyle
    lastPublishedAt = elapsed
  }

  /** Ends what the automation holds. Tells the user when charging can't be given back. */
  suspend fun release() {
    runCatching { smart.release() }.onFailure { if (it is CancellationException) throw it }
    runCatching { screenOff.release() }.onFailure { if (it is CancellationException) throw it }
    val restored = try {
      charging.release()
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (failure: Exception) {
      Log.w(TAG, "Unable to restore charging controls", failure)
      false
    }
    if (!restored) notifier.alarm("charge_restore_failed", context.getString(R.string.charge_restore_failed), context.getString(R.string.charge_restore_detail))
  }

  private companion object {
    const val TAG = "BatteryMonitor"
  }
}
