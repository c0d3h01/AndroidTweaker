package com.c0d3h01.androidtweaker.core.monitor

import android.content.Context
import android.content.Intent
import android.util.Log
import com.c0d3h01.androidtweaker.BatteryMonitorService
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MonitorStatus { STOPPED, STARTING, RUNNING, UNAVAILABLE }

/** Starts and stops the foreground battery monitor and publishes its lifecycle. */
@Singleton
class MonitorLauncher @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val settings: BatterySettingsStore,
) {
  private val mutableStatus = MutableStateFlow(MonitorStatus.STOPPED)
  val status: StateFlow<MonitorStatus> = mutableStatus.asStateFlow()

  internal fun report(status: MonitorStatus) {
    mutableStatus.value = status
  }

  internal fun reportIf(expected: MonitorStatus, status: MonitorStatus) {
    mutableStatus.compareAndSet(expected, status)
  }

  /** Starts only when the user enabled monitoring; safe to call repeatedly. */
  suspend fun startIfEnabled() {
    if (!settings.current().monitorEnabled) return
    val current = mutableStatus.value
    if (current == MonitorStatus.RUNNING || current == MonitorStatus.STARTING) return
    if (!mutableStatus.compareAndSet(current, MonitorStatus.STARTING)) return
    try {
      val intent = Intent(context, BatteryMonitorService::class.java).setAction(BatteryMonitorService.ACTION_START)
      if (context.startForegroundService(intent) == null) mutableStatus.value = MonitorStatus.UNAVAILABLE
    } catch (failure: RuntimeException) {
      Log.w("BatteryMonitor", "Unable to start battery monitor", failure)
      mutableStatus.value = MonitorStatus.UNAVAILABLE
    }
  }

  suspend fun enable() {
    settings.update { it.copy(monitorEnabled = true) }
    startIfEnabled()
  }

  /** The service observes the saved pause and releases its charging hold before stopping. */
  suspend fun disable() {
    settings.update { it.copy(monitorEnabled = false) }
  }
}
