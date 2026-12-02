package com.c0d3h01.androidtweaker.core.automation

import android.os.SystemClock
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.monitor.CHARGE_CONTROL_INTERVAL_MS
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import javax.inject.Inject
import javax.inject.Singleton

/** Enforces and restores only the monitor-owned charging hold. */
@Singleton
class ChargingAutomation @Inject constructor(
  private val files: EngineFiles,
  private val engine: TweakEngine,
  private val access: ShellAccess,
) {
  @Volatile private var lastChargeAt: Long? = null

  fun ownsHold(): Boolean = files.ownsChargeHold()

  /** True when nothing is held or the hold was released. */
  suspend fun release(): Boolean {
    lastChargeAt = null
    if (!ownsHold()) return true
    val shell = access.current(requireRoot = true) ?: return false
    return engine.run(shell, EngineCommand.ChargeReset).ok
  }

  suspend fun tick(reading: BatteryReading, previous: BatteryReading?, features: TuningSettings) {
    val charging = features.charging
    val now = SystemClock.elapsedRealtime()
    val pluggedIn = reading.isPlugged && previous?.isPlugged != true
    // A charging control can make a connected charger disappear from the reported plug state.
    val batteryChanged = previous != null && (reading.level != previous.level ||
      (charging.tempFuse > 0 && reading.tempC?.toInt() != previous.tempC?.toInt()))
    when {
      !charging.active && ownsHold() -> release()
      charging.active && (reading.isPlugged || batteryChanged || ownsHold()) &&
        (pluggedIn || lastChargeAt?.let { now - it >= CHARGE_CONTROL_INTERVAL_MS } != false) -> {
        val shell = access.current(requireRoot = true) ?: return
        lastChargeAt = now
        engine.run(shell, EngineCommand.Charge)
      }
    }
  }
}
