package com.c0d3h01.androidtweaker

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.c0d3h01.androidtweaker.core.common.DeepLink
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.notify.NotificationChannels
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.text.label
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Short-lived foreground service for boot reapply. Applying sysfs tweaks from a
 * manifest receiver would be killed as soon as onReceive returned.
 */
@AndroidEntryPoint
class TweakApplyService : Service() {
  @Inject lateinit var engine: TweakEngine
  @Inject lateinit var access: ShellAccess
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject lateinit var files: EngineFiles

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var applying = false

  override fun onCreate() {
    super.onCreate()
    NotificationChannels.ensure(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val profile = Profile.fromCode(intent?.getIntExtra(EXTRA_CODE, -1))
    if (applying || intent?.action != ACTION_BOOT || profile == null) {
      if (!applying) stopSelf(startId)
      return START_NOT_STICKY
    }
    val name = getString(profile.label)
    promote(notification(getString(R.string.boot_applying, name), ongoing = true))
    applying = true
    scope.launch {
      val result = runCatching {
        check(selection.current().canReapply(profile.code)) { "Boot reapply disabled or profile changed" }
        val result = engine.run(Shell(AccessMode.ROOT, access.requestRootBlocking()), EngineCommand.Apply(profile), fromBoot = true)
        if (result.ok && selection.current().bootApplyPending) result.copy(ok = false) else result
      }.getOrElse { EngineResult.failure(it.message ?: "Boot apply failed", System.currentTimeMillis()) }
      files.record(if (result.ok) "boot: reapplied $name" else "boot: failed $name (${result.output.trim().take(300)})")
      getSystemService(NotificationManager::class.java)?.notify(
        NotificationChannels.ID_BOOT,
        notification(getString(if (result.ok) R.string.boot_applied else R.string.boot_failed, name), ongoing = false),
      )
      delay(2_000)
      stopForeground(STOP_FOREGROUND_DETACH)
      stopSelf()
    }
    return START_NOT_STICKY
  }

  private fun promote(notification: Notification) {
    if (Build.VERSION.SDK_INT >= 34) {
      startForeground(NotificationChannels.ID_BOOT, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NotificationChannels.ID_BOOT, notification)
    }
  }

  private fun notification(text: String, ongoing: Boolean): Notification =
    Notification.Builder(this, NotificationChannels.BOOT)
      .setSmallIcon(R.drawable.ic_stat_tweak)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(text)
      .setContentIntent(NotificationChannels.open(this, DeepLink.TWEAKS))
      .setOngoing(ongoing)
      .setAutoCancel(!ongoing)
      .setCategory(Notification.CATEGORY_SERVICE)
      .build()

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_BOOT = "com.c0d3h01.androidtweaker.BOOT_APPLY"
    const val EXTRA_CODE = "profile_code"
  }
}
