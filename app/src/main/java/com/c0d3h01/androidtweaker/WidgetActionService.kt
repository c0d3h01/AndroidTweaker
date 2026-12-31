package com.c0d3h01.androidtweaker

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.live.WidgetButtons
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Runs what a button on a widget says. A receiver would have ten seconds, and a mode or a root question can take longer. */
@AndroidEntryPoint
class WidgetActionService : Service() {
  @Inject lateinit var buttons: WidgetButtons

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var working = 0

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    NotificationChannels.ensure(this)
    try {
      val notification = Notification.Builder(this, NotificationChannels.LIVE)
        .setSmallIcon(R.drawable.ic_stat_tweak)
        .setContentTitle(getString(R.string.widget_working))
        .setContentIntent(NotificationChannels.open(this, DeepLink.HOME))
        .build()
      if (Build.VERSION.SDK_INT >= 34) startForeground(NotificationChannels.ID_WIDGET, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
      else startForeground(NotificationChannels.ID_WIDGET, notification)
    } catch (failure: RuntimeException) {
      Log.w("Widgets", "Unable to run in the foreground", failure)
      if (working == 0) stopSelf()
      return START_NOT_STICKY
    }
    working++
    scope.launch {
      try {
        WidgetAction.entries.firstOrNull { it.name == intent?.action }?.let { buttons.press(it) }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        Log.w("Widgets", "Unable to run ${intent?.action}", failure)
      } finally {
        if (--working == 0) stopSelf()
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }
}
