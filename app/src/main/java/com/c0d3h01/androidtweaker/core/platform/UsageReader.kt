package com.c0d3h01.androidtweaker.core.platform

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.c0d3h01.androidtweaker.domain.battery.AppUsage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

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

  fun settingsIntent(): Intent =
    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

  @Volatile private var foreground: String? = null
  @Volatile private var scannedTo = 0L

  /**
   * The app on screen, from usage events. Reads only events since the last
   * call, so polling every few seconds stays cheap; null without Usage access.
   */
  fun foreground(): String? {
    if (!hasAccess()) return null
    val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
    val now = System.currentTimeMillis()
    val reset = scannedTo == 0L || now < scannedTo || now - scannedTo > FOREGROUND_LOOKBACK_MS
    if (reset) foreground = null
    val from = if (reset) now - FOREGROUND_LOOKBACK_MS else scannedTo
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
    val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_BEST, since, System.currentTimeMillis()).orEmpty()
    val grouped = linkedMapOf<String, Pair<Long, Int>>()
    for (stat in stats) {
      val previous = grouped[stat.packageName]
      grouped[stat.packageName] = (previous?.first ?: 0L) + stat.totalTimeInForeground to
        (previous?.second ?: 0) + if (stat.lastTimeUsed >= since) 1 else 0
    }
    val total = grouped.values.sumOf { it.first }.coerceAtLeast(1L)
    val pm = context.packageManager
    return grouped.entries.filter { it.value.first >= 30_000 }.sortedByDescending { it.value.first }.take(limit)
      .map { (pkg, value) ->
        val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
          .getOrDefault(pkg.substringAfterLast('.'))
        AppUsage(pkg, label, value.first, value.second, value.first.toFloat() / total)
      }
  }

  private companion object {
    const val FOREGROUND_LOOKBACK_MS = 6 * 60 * 60_000L
  }
}
