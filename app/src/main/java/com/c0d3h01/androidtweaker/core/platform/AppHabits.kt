package com.c0d3h01.androidtweaker.core.platform

import android.app.AlarmManager
import android.app.WallpaperManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.domain.tuning.SleepApp
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Why an app has to stay awake. */
enum class Keep { CALLS, MESSAGES, HOME, KEYBOARD, HELPER, ADMIN, NOTIFICATIONS, VPN, ALARM, WALLPAPER, SHIZUKU }

/** An app's habits, and why it has to stay awake if it does. */
data class AppHabit(val packageName: String, val own: Boolean, val keep: Keep?, val usedAt: Long?, val days: Int) {
  /** [chosen]: the user wants it awake. */
  fun toSleepApp(chosen: Boolean) = SleepApp(packageName, own, kept = chosen || keep != null, usedAt = usedAt, days = days)
}

/** How the installed apps are used, and which of them the phone needs all the time. */
@Singleton
class AppHabits @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val usage: UsageReader,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  suspend fun read(): List<AppHabit> = withContext(io) {
    val pm = context.packageManager
    val needed = needed()
    val hasUsage = usage.hasAccess()
    val (lastUsed, days) = if (hasUsage) used() else emptyMap<String, Long>() to emptyMap()
    pm.getInstalledApplications(0).filter { it.packageName != context.packageName }.map { app ->
      val name = app.packageName
      // An app that was never opened counts from the day it was installed.
      val installed = runCatching { pm.getPackageInfo(name, 0).firstInstallTime }.getOrNull()
      AppHabit(
        name, own = app.flags and ApplicationInfo.FLAG_SYSTEM == 0, keep = needed[name],
        usedAt = if (hasUsage) listOfNotNull(lastUsed[name], installed).maxOrNull() else null, days = days[name] ?: 0,
      )
    }
  }

  /** When each app was last on screen, and on how many of the last seven days. */
  private fun used(): Pair<Map<String, Long>, Map<String, Int>> {
    val manager = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap<String, Long>() to emptyMap()
    val now = System.currentTimeMillis()
    fun stats(interval: Int, days: Long) =
      runCatching { manager.queryUsageStats(interval, now - days * DAY_MS, now) }.getOrNull().orEmpty().filter { it.totalTimeInForeground > 0 }
    val daily = stats(UsageStatsManager.INTERVAL_DAILY, 7)
    val last = (daily + stats(UsageStatsManager.INTERVAL_YEARLY, 2 * 365)).groupBy { it.packageName }.mapValues { (_, all) -> all.maxOf { it.lastTimeUsed } }
    // Android may return more than one entry for a day.
    val days = daily.groupBy { it.packageName }.mapValues { (_, all) -> all.distinctBy { it.firstTimeStamp / DAY_MS }.size }
    return last to days
  }

  /** Earlier reasons win. What can't be found out is left out. */
  private fun needed(): Map<String, Keep> {
    val pm = context.packageManager
    val found = LinkedHashMap<String, Keep>()
    fun add(keep: Keep, names: () -> Iterable<String?>) {
      runCatching(names).getOrNull()?.forEach { if (it != null) found.putIfAbsent(it, keep) }
    }
    fun activities(intent: Intent) = pm.queryIntentActivities(intent, 0).map { it.activityInfo?.packageName }
    add(Keep.CALLS) { listOf(context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage) }
    add(Keep.MESSAGES) { listOf(Telephony.Sms.getDefaultSmsPackage(context)) }
    add(Keep.HOME) { listOf(pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName) }
    add(Keep.KEYBOARD) { context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList.orEmpty().map { it.packageName } }
    add(Keep.HELPER) {
      Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').map { it.substringBefore('/') }
    }
    add(Keep.ADMIN) { context.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName } }
    add(Keep.NOTIFICATIONS) { NotificationManagerCompat.getEnabledListenerPackages(context) }
    add(Keep.VPN) { pm.queryIntentServices(Intent(VpnService.SERVICE_INTERFACE), 0).map { it.serviceInfo?.packageName } }
    add(Keep.ALARM) { listOf(context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent?.creatorPackage) }
    add(Keep.ALARM) { activities(Intent(AlarmClock.ACTION_SET_ALARM)) }
    add(Keep.WALLPAPER) { listOf(WallpaperManager.getInstance(context).wallpaperInfo?.packageName) }
    add(Keep.SHIZUKU) { listOf("moe.shizuku.privileged.api") }
    return found
  }

  private companion object {
    const val DAY_MS = 24 * 3_600_000L
  }
}
