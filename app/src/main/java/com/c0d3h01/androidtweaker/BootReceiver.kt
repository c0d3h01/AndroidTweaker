package com.c0d3h01.androidtweaker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Restarts monitoring and, when authorized, reapplies the last root-confirmed profile. */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {
  @Inject lateinit var launcher: MonitorLauncher
  @Inject lateinit var selection: ProfileSelectionStore
  @Inject @ApplicationScope lateinit var scope: CoroutineScope

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val pending = goAsync()
    scope.launch {
      try {
        launcher.startIfEnabled()
        val current = selection.current()
        if (current.canReapply(current.code)) {
          runCatching {
            context.startForegroundService(
              Intent(context, TweakApplyService::class.java)
                .setAction(TweakApplyService.ACTION_BOOT)
                .putExtra(TweakApplyService.EXTRA_CODE, current.code),
            )
          }
        }
      } finally {
        pending.finish()
      }
    }
  }
}
