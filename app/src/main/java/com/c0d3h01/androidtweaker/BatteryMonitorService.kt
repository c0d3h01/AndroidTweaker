package com.c0d3h01.androidtweaker

import android.app.Notification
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
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.monitor.BatteryMonitor
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.notify.BatteryNotifier
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps [BatteryMonitor] running in the foreground.
 * Event driven: broadcasts and settings changes wake it; timers only as needed.
 */
@AndroidEntryPoint
class BatteryMonitorService : Service() {
  @Inject lateinit var launcher: MonitorLauncher
  @Inject lateinit var settingsStore: BatterySettingsStore
  @Inject lateinit var tuning: TuningStore
  @Inject lateinit var notifier: BatteryNotifier
  @Inject lateinit var access: ShellAccess
  @Inject lateinit var autoProfiles: AutoProfileStore
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject lateinit var monitor: BatteryMonitor

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val changes = Channel<Unit>(Channel.CONFLATED)
  private val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      changes.trySend(Unit)
    }
  }
  private var running = false
  private var lastStartId = 0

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
      val wakeAt = listOfNotNull(fullAt, monitor.smartAt).minOrNull()
      val changed = if (wakeAt == null) changes.receive().let { true }
        else withTimeoutOrNull((wakeAt - SystemClock.elapsedRealtime()).coerceAtLeast(1L)) { changes.receive() } != null
      if (changed) {
        delay(EVENT_BATCH_MS)
        changes.tryReceive()
      }
      try {
        // Watching the app on screen needs none of the sensors, history or notifications.
        val now = SystemClock.elapsedRealtime()
        if (!changed && fullAt.let { it == null || now < it } && monitor.watchApp()) continue
        val settings = settingsStore.current()
        if (!settings.monitorEnabled) {
          shutDown()
          return
        }
        fullAt = monitor.tick(settings)?.let { SystemClock.elapsedRealtime() + it }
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

  private suspend fun shutDown() {
    monitor.release()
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
