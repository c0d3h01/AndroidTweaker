package com.c0d3h01.androidtweaker.core.live

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.util.Log
import com.c0d3h01.androidtweaker.LiveService
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** Turns the overlay and live widgets on and off. */
@Singleton
class LiveController @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val settings: LiveSettingsStore,
  private val access: ShellAccess,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  /** The widget that the user wants to change, by its number. Null: the next one. */
  val editing = MutableStateFlow<Int?>(null)

  fun mayDraw(): Boolean = Settings.canDrawOverlays(context)

  suspend fun update(change: (LiveSettings) -> LiveSettings) {
    settings.update { change(it).sanitized() }
    startIfActive()
  }

  /** The service ends itself when nothing needs it any more. */
  suspend fun startIfActive() {
    val now = settings.current()
    if (now.widgetSeconds == 0 && !(now.overlay && mayDraw())) return
    try {
      context.startForegroundService(Intent(context, LiveService::class.java))
    } catch (failure: RuntimeException) {
      Log.w("LiveService", "Unable to start", failure)
    }
  }

  /** A connected shell allows it at once; otherwise Android's page opens. */
  suspend fun allowDrawing(): Boolean {
    if (mayDraw()) return true
    access.restore()
    withContext(io) {
      val user = Process.myUid() / 100_000
      access.current()?.let { shell -> runCatching { shell.runner.run("cmd appops set --user $user ${context.packageName} SYSTEM_ALERT_WINDOW allow") } }
    }
    if (mayDraw()) return true
    val page = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(page) }
    return false
  }
}
