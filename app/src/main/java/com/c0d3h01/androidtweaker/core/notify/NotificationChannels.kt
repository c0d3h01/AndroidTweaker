package com.c0d3h01.androidtweaker.core.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.RingtoneManager
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink

/** Channel IDs and notification IDs are a compatibility contract with installed 2.x builds. */
object NotificationChannels {
  const val MONITOR = "battery_monitor"
  const val ALARMS = "battery_alarms"
  const val REPORTS = "battery_reports"
  const val ACTIVITY = "activity_updates"
  const val BOOT = "boot_apply"
  const val UPDATES = "app_updates"
  const val LIVE = "live_overlay"

  const val ID_BOOT = 41
  const val ID_ACTIVITY = 42
  const val ID_MONITOR = 43
  const val ID_UPDATE = 44
  const val ID_LIVE = 45
  const val ID_WIDGET = 46
  const val ID_ALARM_BASE = 500
  const val ID_REPORT_BASE = 600

  fun ensure(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    fun create(id: String, name: Int, desc: Int, importance: Int, configure: NotificationChannel.() -> Unit = {}) {
      if (manager.getNotificationChannel(id) != null) return
      manager.createNotificationChannel(
        NotificationChannel(id, context.getString(name), importance).apply {
          description = context.getString(desc)
          configure()
        },
      )
    }
    create(MONITOR, R.string.channel_monitor_name, R.string.channel_monitor_desc, NotificationManager.IMPORTANCE_LOW) {
      setShowBadge(false); enableVibration(false); setSound(null, null)
      lockscreenVisibility = Notification.VISIBILITY_PUBLIC
    }
    create(ALARMS, R.string.channel_alarms_name, R.string.channel_alarms_desc, NotificationManager.IMPORTANCE_HIGH) {
      enableVibration(true); setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
    }
    create(REPORTS, R.string.channel_summary_name, R.string.channel_summary_desc, NotificationManager.IMPORTANCE_DEFAULT) {
      setShowBadge(false)
    }
    create(ACTIVITY, R.string.channel_activity_name, R.string.channel_activity_desc, NotificationManager.IMPORTANCE_LOW) {
      setShowBadge(false); enableVibration(false); setSound(null, null)
    }
    create(UPDATES, R.string.channel_updates_name, R.string.channel_updates_desc, NotificationManager.IMPORTANCE_DEFAULT) {
      setShowBadge(true)
    }
    create(LIVE, R.string.channel_live_name, R.string.channel_live_desc, NotificationManager.IMPORTANCE_LOW) {
      setShowBadge(false); enableVibration(false); setSound(null, null)
    }
    create(BOOT, R.string.channel_boot_name, R.string.channel_boot_desc, NotificationManager.IMPORTANCE_LOW) {
      setShowBadge(false)
    }
  }

  fun open(context: Context, link: DeepLink, requestCode: Int = link.ordinal): PendingIntent =
    PendingIntent.getActivity(
      context, requestCode, link.intent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

  fun allowed(context: Context, channel: String): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    if (!manager.areNotificationsEnabled()) return false
    val c = manager.getNotificationChannel(channel)
    return c == null || c.importance != NotificationManager.IMPORTANCE_NONE
  }
}
