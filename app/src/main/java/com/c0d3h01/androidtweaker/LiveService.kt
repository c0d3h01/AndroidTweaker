package com.c0d3h01.androidtweaker

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.live.LiveController
import com.c0d3h01.androidtweaker.core.live.LiveSource
import com.c0d3h01.androidtweaker.core.live.OverlayWindow
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Reads the phone for the overlay and the live widgets, and rests while the screen is off. */
@AndroidEntryPoint
class LiveService : Service() {
  @Inject lateinit var store: LiveSettingsStore
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject lateinit var source: LiveSource
  @Inject lateinit var controller: LiveController
  @Inject lateinit var widgets: WidgetPainter

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val awake = MutableStateFlow(true)
  /** Counts the starts. Each may follow a new permission. */
  private val starts = MutableStateFlow(0)
  private var overlay: OverlayWindow? = null
  private var running = false
  private var lastStartId = 0
  private var widgetsAt = 0L

  private val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      awake.value = intent.action != Intent.ACTION_SCREEN_OFF
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    lastStartId = startId
    NotificationChannels.ensure(this)
    try {
      val notification = notification(LiveSettings(overlay = true))
      if (Build.VERSION.SDK_INT >= 34) startForeground(NotificationChannels.ID_LIVE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
      else startForeground(NotificationChannels.ID_LIVE, notification)
    } catch (failure: RuntimeException) {
      Log.w("LiveService", "Unable to run in the foreground", failure)
      stopSelf(startId)
      return START_NOT_STICKY
    }
    when (intent?.action) {
      ACTION_HIDE -> scope.launch { store.update { it.copy(overlay = false) } }
      ACTION_LOCK -> scope.launch { store.update { it.copy(locked = !it.locked) } }
    }
    starts.value++
    if (!running) begin()
    return START_STICKY
  }

  private fun begin() {
    running = true
    awake.value = getSystemService(PowerManager::class.java).isInteractive
    val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
    ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    val window = OverlayWindow(
      this,
      onMoved = { x, y -> scope.launch { store.update { it.copy(x = x, y = y) } } },
      onOpen = { runCatching { startActivity(DeepLink.LIVE.intent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
    ).also { overlay = it }
    // Every start counts, also one that changes nothing: a late one has to be stopped again.
    val settings = combine(store.data, starts) { now, _ -> now.sanitized().let { if (controller.mayDraw()) it else it.copy(overlay = false) } }
    scope.launch {
      combine(settings, selection.data) { now, chosen -> now to chosen.profile }.collect { (now, profile) ->
        // Stays alive if a newer start is on its way.
        if (!now.active) return@collect stopSelf(lastStartId)
        window.update(now, profile)
        getSystemService(NotificationManager::class.java)?.notify(NotificationChannels.ID_LIVE, notification(now))
      }
    }
    scope.launch {
      combine(settings, awake) { now, on -> now.readEveryMs.takeIf { on && now.active } to now.widgetSeconds }.distinctUntilChanged().collectLatest { (every, widgetSeconds) ->
        if (every == null) return@collectLatest
        source.samples(every).collect { sample ->
          window.show(sample)
          val now = SystemClock.elapsedRealtime()
          if (widgetSeconds > 0 && now - widgetsAt >= widgetSeconds * 1000L - 200) {
            widgetsAt = now
            widgets.live(listOf(sample))
          }
        }
      }
    }
  }

  private fun notification(settings: LiveSettings): Notification {
    fun action(name: String, code: Int) = PendingIntent.getForegroundService(
      this, code, Intent(this, LiveService::class.java).setAction(name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val icon = Icon.createWithResource(this, R.drawable.ic_stat_tweak)
    return Notification.Builder(this, NotificationChannels.LIVE)
      .setSmallIcon(R.drawable.ic_stat_tweak)
      .setContentTitle(getString(if (settings.overlay) R.string.live_notification_overlay else R.string.live_notification_widgets))
      .setContentText(getString(if (!settings.overlay) R.string.live_notification_widgets_body else if (settings.locked) R.string.live_notification_locked else R.string.live_notification_free))
      .setContentIntent(NotificationChannels.open(this, DeepLink.LIVE))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setShowWhen(false)
      .apply {
        if (settings.overlay) {
          addAction(Notification.Action.Builder(icon, getString(if (settings.locked) R.string.live_unlock else R.string.live_lock), action(ACTION_LOCK, 1)).build())
          addAction(Notification.Action.Builder(icon, getString(R.string.live_hide), action(ACTION_HIDE, 2)).build())
        }
      }
      .build()
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    overlay?.redraw()
  }

  override fun onDestroy() {
    scope.cancel()
    overlay?.hide()
    if (running) runCatching { unregisterReceiver(receiver) }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  private companion object {
    const val ACTION_HIDE = "com.c0d3h01.androidtweaker.LIVE_HIDE"
    const val ACTION_LOCK = "com.c0d3h01.androidtweaker.LIVE_LOCK"
  }
}
