package com.c0d3h01.androidtweaker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.live.LiveController
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.scripts.StartScripts
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Restarts monitoring and the overlay after a restart of the phone or an update of the app, both of
 * which end it. After a restart it also reapplies the profile, when authorized, and runs
 * the scripts that the user wants at the start.
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
  @Inject lateinit var launcher: MonitorLauncher
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject lateinit var scripts: StartScripts
  @Inject lateinit var live: LiveController
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onReceive(context: Context, intent: Intent) {
    val booted = intent.action == Intent.ACTION_BOOT_COMPLETED
    if (!booted && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
    val pending = goAsync()
    scope.launch {
      try {
        launcher.startIfEnabled()
        live.startIfActive()
        val current = selection.current()
        val reapply = current.canReapply(current.code)
        if (booted && (reapply || scripts.due())) {
          runCatching {
            context.startForegroundService(
              Intent(context, TweakApplyService::class.java)
                .setAction(TweakApplyService.ACTION_BOOT)
                .putExtra(TweakApplyService.EXTRA_CODE, if (reapply) current.code else -1),
            )
          }
        }
      } finally {
        pending.finish()
      }
    }
  }
}
