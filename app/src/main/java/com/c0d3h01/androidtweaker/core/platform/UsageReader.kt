package com.c0d3h01.androidtweaker.core.platform

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.AppUsage
import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEvent
import com.c0d3h01.androidtweaker.domain.battery.analysis.ScreenEventType
import com.c0d3h01.androidtweaker.domain.battery.analysis.screenTime
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Optional UsageStats adapter for "which apps ran during this discharge". */
@Singleton
class UsageReader @Inject constructor(@param:ApplicationContext private val context: Context) {
  fun hasAccess(): Boolean {
    val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
    val mode = if (Build.VERSION.SDK_INT >= 29) {
      // Still the only way to read this app-op without noting it on API 29+; its
      // replacement is not available back to the app's minimum SDK.
      @Suppress("DEPRECATION")
      ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    } else {
      @Suppress("DEPRECATION")
      ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
  }

  /**
   * The user asked for access. A connected shell turns it on at once; otherwise Android's page opens.
   * Newer Android versions grey that page out for apps installed from a file, see [openAppInfo].
   */
  suspend fun request(shell: ShellAccess): Boolean {
    shell.restore()
    if (withContext(Dispatchers.IO) { shell.current()?.let { grant(it.runner) } == true }) return true
    // Some builds have no per-app page; fall back to the list of apps.
    if (!open(Settings.ACTION_USAGE_ACCESS_SETTINGS, thisApp)) open(Settings.ACTION_USAGE_ACCESS_SETTINGS, null)
    return false
  }

  /** Some phones refuse this to the ADB shell, so only the resulting access counts. */
  internal fun grant(runner: CommandRunner): Boolean {
    val user = android.os.Process.myUid() / 100_000
    runCatching { runner.run("cmd appops set --user $user ${context.packageName} GET_USAGE_STATS allow") }
    return hasAccess()
  }

  /** The only place where a user can allow restricted settings. */
  fun openAppInfo() {
    open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, thisApp)
  }

  private val thisApp get() = Uri.parse("package:${context.packageName}")

  private fun open(action: String, data: Uri?): Boolean =
    runCatching { context.startActivity(Intent(action, data).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

  @Volatile private var foreground: String? = null
  @Volatile private var scannedTo = 0L

  /**
   * The app on screen, from usage events. Reads only events since the last
   * call, so polling every few seconds stays cheap. Needs [hasAccess].
   */
  fun foreground(): String? {
    val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
    val now = System.currentTimeMillis()
    val reset = scannedTo == 0L || now < scannedTo || now - scannedTo > FOREGROUND_LOOKBACK_MS
    if (reset) foreground = null
    val from = if (reset) now - FOREGROUND_LOOKBACK_MS else scannedTo - LATE_MS
    val events = runCatching { manager.queryEvents(from, now) }.getOrNull() ?: return null
    val event = UsageEvents.Event()
    while (events.hasNextEvent()) {
      events.getNextEvent(event)
      @Suppress("DEPRECATION")
      when (event.eventType) {
        UsageEvents.Event.MOVE_TO_FOREGROUND -> foreground = event.packageName
        UsageEvents.Event.MOVE_TO_BACKGROUND -> if (foreground == event.packageName) foreground = null
      }
    }
    scannedTo = now
    return foreground
  }

  fun apps(since: Long, limit: Int = 8): List<AppUsage> {
    if (!hasAccess()) return emptyList()
    val manager = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
    val now = System.currentTimeMillis()
    // Android's own totals cover whole days, so count the events since the charge instead.
    val events = runCatching { manager.queryEvents(since - OPEN_BEFORE_MS, now) }.getOrNull() ?: return emptyList()
    val times = screenTime(events.screenEvents(), since, now)
    val total = times.values.sum().coerceAtLeast(1L)
    val pm = context.packageManager
    return times.entries.filter { it.value >= 30_000 }.sortedByDescending { it.value }.take(limit)
      .map { (pkg, value) ->
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
          .getOrDefault(pkg.substringAfterLast('.'))
        AppUsage(pkg, label, value, value.toFloat() / total)
      }
  }

  @Suppress("DEPRECATION")
  private fun UsageEvents.screenEvents(): Sequence<ScreenEvent> = sequence {
    val event = UsageEvents.Event()
    while (hasNextEvent()) {
      getNextEvent(event)
      val type = when (event.eventType) {
        UsageEvents.Event.MOVE_TO_FOREGROUND -> ScreenEventType.SHOWN
        UsageEvents.Event.MOVE_TO_BACKGROUND -> ScreenEventType.HIDDEN
        UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> ScreenEventType.SCREEN_OFF
        else -> continue
      }
      yield(ScreenEvent(event.timeStamp, type, event.packageName.orEmpty(), event.className))
    }
  }

  private companion object {
    /** Finds apps that were already open when the charge ended. */
    const val OPEN_BEFORE_MS = 60 * 60_000L
    const val FOREGROUND_LOOKBACK_MS = 6 * 60 * 60_000L
    /** Android may write an event down this much later. Reading one twice changes nothing. */
    const val LATE_MS = 2_000L
  }
}
