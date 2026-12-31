package com.c0d3h01.androidtweaker

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.c0d3h01.androidtweaker.core.automation.ChargingAutomation
import com.c0d3h01.androidtweaker.core.automation.ScreenOffAutomation
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ReportMarkersStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.notify.BatteryNotifier
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.analysis.OVERNIGHT_WINDOW_MS
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.overnightDrain
import com.c0d3h01.androidtweaker.domain.battery.analysis.summarySince
import com.c0d3h01.androidtweaker.domain.battery.monitor.BatteryAlert
import com.c0d3h01.androidtweaker.domain.battery.monitor.BatteryAlertPolicy
import com.c0d3h01.androidtweaker.domain.battery.monitor.ReportSchedule
import com.c0d3h01.androidtweaker.domain.battery.monitor.SessionTracker
import com.c0d3h01.androidtweaker.domain.battery.monitor.monitorRefreshDelayMs
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The live battery monitor: one foreground notification, live status-bar value,
 * session tracking, charging summaries, alarms, reports and charging automation.
 * Event driven: broadcasts and settings changes wake it; timers only as needed.
 */
@AndroidEntryPoint
class BatteryMonitorService : Service() {
  @Inject lateinit var launcher: MonitorLauncher
  @Inject lateinit var settingsStore: BatterySettingsStore
  @Inject lateinit var markers: ReportMarkersStore
  @Inject lateinit var tuning: TuningStore
  @Inject lateinit var history: BatteryHistoryRepository
  @Inject lateinit var reader: BatteryReader
  @Inject lateinit var notifier: BatteryNotifier
  @Inject lateinit var access: ShellAccess
  @Inject lateinit var charging: ChargingAutomation
  @Inject lateinit var screenOff: ScreenOffAutomation
  @Inject lateinit var smart: SmartSwitching
  @Inject lateinit var autoProfiles: AutoProfileStore
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject lateinit var ledger: DeviceLedger
  @Inject lateinit var widgets: WidgetPainter

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val changes = Channel<Unit>(Channel.CONFLATED)
  private val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      changes.trySend(Unit)
    }
  }
  private var running = false
  private var lastStartId = 0
  private val sessions = SessionTracker()
  private val alerts = BatteryAlertPolicy()
  private var lastReading: BatteryReading? = null
  private var lastSampleAt: Long? = null
  private var lastPublishedAt = 0L
  private var published: Pair<BatteryReading, Int>? = null
  private var automationRetryAt = 0L
  /** When Smart switching wants to look again, on the clock that counts sleep. */
  private var smartAt: Long? = null
  private var lastAnomalyAt = 0L

  override fun onCreate() {
    super.onCreate()
    NotificationChannels.ensure(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    lastStartId = startId
    if (intent?.action == ACTION_STOP) {
      scope.launch { launcher.disable() }
      changes.trySend(Unit)
      if (!running) stopSelf(startId)
      return START_NOT_STICKY
    }
    if (!running) {
      try {
        promote(notifier.starting())
      } catch (failure: RuntimeException) {
        Log.w(TAG, "Unable to promote battery monitor", failure)
        launcher.report(MonitorStatus.UNAVAILABLE)
        stopSelf(startId)
        return START_NOT_STICKY
      }
      val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
        addAction(Intent.ACTION_POWER_CONNECTED)
        addAction(Intent.ACTION_POWER_DISCONNECTED)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_SCREEN_OFF)
      }
      ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
      running = true
      launcher.report(MonitorStatus.RUNNING)
      changes.trySend(Unit)
      scope.launch {
        launch { settingsStore.data.drop(1).collect { changes.trySend(Unit) } }
        launch { tuning.data.drop(1).collect { changes.trySend(Unit) } }
        launch { autoProfiles.data.drop(1).collect { changes.trySend(Unit) } }
        launch { selection.data.drop(1).collect { changes.trySend(Unit) } }
        loop()
        coroutineContext.cancelChildren()
      }
    }
    return START_STICKY
  }

  private suspend fun loop() {
    // Charging and screen-off automation need the shell after a reboot too.
    runCatching { access.restore() }
    var fullAt: Long? = null
    var retryDelay = 0L
    while (scope.isActive) {
      val wakeAt = listOfNotNull(fullAt, smartAt).minOrNull()
      val changed = if (wakeAt == null) changes.receive().let { true }
        else withTimeoutOrNull((wakeAt - SystemClock.elapsedRealtime()).coerceAtLeast(1L)) { changes.receive() } != null
      if (changed) {
        delay(EVENT_BATCH_MS)
        changes.tryReceive()
      }
      try {
        // Watching the app on screen needs none of the sensors, history or notifications.
        val reading = lastReading
        val now = SystemClock.elapsedRealtime()
        if (!changed && reading != null && fullAt.let { it == null || now < it }) {
          smartAt = null
          automate { runSmart(reading) }
          continue
        }
        val settings = settingsStore.current()
        if (!settings.monitorEnabled) {
          shutDown()
          return
        }
        smartAt = null
        fullAt = tick(settings)?.let { SystemClock.elapsedRealtime() + it }
        retryDelay = 0L
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        if (retryDelay == 0L) Log.w(TAG, "Battery monitor update failed", failure)
        retryDelay = (retryDelay * 2).coerceIn(30_000L, 300_000L)
        delay(retryDelay)
        changes.trySend(Unit)
      }
    }
  }

  private suspend fun tick(settings: BatterySettings): Long? {
    val reading = reader.read()
    scope.coroutineContext.ensureActive()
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
      if (features.charging.active || features.screenAutomation || charging.ownsHold() || smartOn || ledger.current().pending) access.restore()
      charging.tick(reading, previous, features)
      screenOff.tick(reading, previous, features)
      runSmart(reading)
    }
    return next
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
    val clock = LocalDateTime.now()
    val marks = markers.current()
    ReportSchedule.overnightDue(settings, clock, marks.overnightDay)?.let { day ->
      markers.update { it.copy(overnightDay = day) }
      overnightDrain(history.samplesSince(now - OVERNIGHT_WINDOW_MS), now)?.let(notifier::overnight)
    }
    ReportSchedule.weeklyDue(settings, clock, marks.weeklyWeek)?.let { week ->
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
        getSystemService(NotificationManager::class.java)?.notify(NotificationChannels.ID_MONITOR, notification)
      }
    }
    if (launcher.status.value == MonitorStatus.RUNNING) widgets.battery(reading)
    published = reading to settings.iconStyle
    lastPublishedAt = elapsed
  }

  private suspend fun shutDown() {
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
    if (!restored) notifier.alarm("charge_restore_failed", getString(R.string.charge_restore_failed), getString(R.string.charge_restore_detail))
    withContext(Dispatchers.Main.immediate) {
      unregisterReceiver(receiver)
      running = false
      stopForeground(STOP_FOREGROUND_REMOVE)
      // Keeps the service alive if a newer start is already on its way.
      stopSelf(lastStartId)
      launcher.stopped()
    }
  }

  private fun promote(notification: Notification) {
    if (Build.VERSION.SDK_INT >= 34) {
      startForeground(NotificationChannels.ID_MONITOR, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NotificationChannels.ID_MONITOR, notification)
    }
  }

  override fun onDestroy() {
    scope.cancel()
    if (running) runCatching { unregisterReceiver(receiver) }
    launcher.reportIf(MonitorStatus.RUNNING, MonitorStatus.STOPPED)
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START = "com.c0d3h01.androidtweaker.BATTERY_MONITOR_START"
    const val ACTION_STOP = "com.c0d3h01.androidtweaker.BATTERY_MONITOR_STOP"
    private const val TAG = "BatteryMonitor"
    private const val EVENT_BATCH_MS = 350L
  }
}
