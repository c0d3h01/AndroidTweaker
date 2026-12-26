package com.c0d3h01.androidtweaker.core.update

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Daily background check; posts one notification per new release. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
  @EntryPoint
  @InstallIn(SingletonComponent::class)
  interface Deps {
    fun updates(): UpdateManager
    fun settings(): AppSettingsStore
  }

  override suspend fun doWork(): Result {
    val deps = EntryPointAccessors.fromApplication(applicationContext, Deps::class.java)
    val settings = deps.settings()
    if (!settings.current().autoUpdateCheck) return Result.success()
    val updates = deps.updates()
    val before = settings.current().lastUpdateCheck
    val info = updates.check()
      // Nothing was reached: try again soon instead of tomorrow.
      ?: return if (settings.current().lastUpdateCheck == before && updates.state.value.isQuiet && runAttemptCount < 3) Result.retry() else Result.success()
    if (updates.state.value != UpdateState.Available(info)) return Result.success()
    val version = info.version.toString()
    if (settings.current().notifiedVersion == version) return Result.success()
    if (!NotificationChannels.allowed(applicationContext, NotificationChannels.UPDATES)) return Result.success()
    NotificationChannels.ensure(applicationContext)
    val notification = Notification.Builder(applicationContext, NotificationChannels.UPDATES)
      .setSmallIcon(R.drawable.ic_stat_tweak)
      .setContentTitle(applicationContext.getString(R.string.update_notification_title, version))
      .setContentText(applicationContext.getString(R.string.update_notification_body))
      .setContentIntent(NotificationChannels.open(applicationContext, DeepLink.SETTINGS))
      .setAutoCancel(true)
      .build()
    applicationContext.getSystemService(NotificationManager::class.java)?.notify(NotificationChannels.ID_UPDATE, notification)
    settings.update { it.copy(notifiedVersion = version) }
    return Result.success()
  }

  companion object {
    private const val NAME = "update-check"

    fun schedule(context: Context) {
      val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setInitialDelay(6, TimeUnit.HOURS)
        .build()
      WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
  }
}
