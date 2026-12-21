package com.c0d3h01.androidtweaker.core.notify

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.text.label
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Low-priority, single-slot notices for confirmed actions the user may want to
 * see after leaving the app. Every post replaces the previous one; no sound.
 */
@Singleton
class ActivityNotifier @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val settings: AppSettingsStore,
) {
  fun allowed(): Boolean = NotificationChannels.allowed(context, NotificationChannels.ACTIVITY)

  fun openChannelSettings() {
    NotificationChannels.ensure(context)
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
          .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
          .putExtra(Settings.EXTRA_CHANNEL_ID, NotificationChannels.ACTIVITY)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
      )
    }
  }

  suspend fun profileApplied(profile: Profile) = post(
    context.getString(R.string.notice_profile_applied),
    context.getString(R.string.notice_profile_applied_body, context.getString(profile.label), TimeText.clock(context)),
    DeepLink.TWEAKS,
  )

  suspend fun shared(what: String) = post(
    context.getString(R.string.notice_shared), "$what · ${TimeText.clock(context)}", DeepLink.LOGS,
  )

  private suspend fun post(title: String, body: String, link: DeepLink) {
    if (!settings.current().activityNotifications || !allowed()) return
    NotificationChannels.ensure(context)
    val notification = Notification.Builder(context, NotificationChannels.ACTIVITY)
      .setSmallIcon(R.drawable.ic_stat_tweak)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(Notification.BigTextStyle().bigText(body))
      .setContentIntent(NotificationChannels.open(context, link))
      .setAutoCancel(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_STATUS)
      .build()
    runCatching { context.getSystemService(NotificationManager::class.java)?.notify(NotificationChannels.ID_ACTIVITY, notification) }
  }
}
