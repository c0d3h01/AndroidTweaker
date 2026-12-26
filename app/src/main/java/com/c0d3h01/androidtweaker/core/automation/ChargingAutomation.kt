package com.c0d3h01.androidtweaker.core.automation

import android.os.SystemClock
import com.c0d3h01.androidtweaker.core.engine.EngineFiles
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.monitor.CHARGE_CONTROL_INTERVAL_MS
import com.c0d3h01.androidtweaker.domain.battery.monitor.mayHold
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the charging rules are doing, for the Features tab. */
enum class ChargingStatus { IDLE, HOLDING, NO_ROOT, UNSUPPORTED }

/** Enforces and restores only the monitor-owned charging hold. */
@Singleton
class ChargingAutomation @Inject constructor(
  private val files: EngineFiles,
  private val engine: TweakEngine,
  private val access: ShellAccess,
) {
  @Volatile private var lastChargeAt: Long? = null
  private val mutableStatus = MutableStateFlow(ChargingStatus.IDLE)
  val status: StateFlow<ChargingStatus> = mutableStatus.asStateFlow()

  fun ownsHold(): Boolean = files.ownsChargeHold()

  /** True when nothing is held or the hold was released. */
  suspend fun release(): Boolean {
    lastChargeAt = null
    val shell = if (ownsHold()) access.current(requireRoot = true) ?: return false else null
    val released = shell == null || engine.run(shell, EngineCommand.ChargeReset).ok
    if (released) mutableStatus.value = ChargingStatus.IDLE
    return released
  }

  suspend fun tick(reading: BatteryReading, previous: BatteryReading?, features: TuningSettings) {
    val charging = features.charging
    val now = SystemClock.elapsedRealtime()
    val pluggedIn = reading.isPlugged && previous?.isPlugged != true
    // A charging control can make a connected charger disappear from the reported plug state.
    val batteryChanged = previous != null && (reading.level != previous.level ||
      (charging.tempFuse > 0 && reading.tempC?.toInt() != previous.tempC?.toInt()))
    when {
      !charging.active -> if (ownsHold() || status.value != ChargingStatus.IDLE) release()
      !ownsHold() && !charging.mayHold(reading.level, reading.tempC) -> mutableStatus.value = ChargingStatus.IDLE
      (reading.isPlugged || batteryChanged || ownsHold()) &&
        (pluggedIn || lastChargeAt?.let { now - it >= CHARGE_CONTROL_INTERVAL_MS } != false) -> {
        val shell = access.current(requireRoot = true)
        if (shell == null) {
          mutableStatus.value = ChargingStatus.NO_ROOT
          return
        }
        lastChargeAt = now
        val result = engine.run(shell, EngineCommand.Charge)
        mutableStatus.value = when {
          ownsHold() -> ChargingStatus.HOLDING
          NO_CONTROL in result.output -> ChargingStatus.UNSUPPORTED
          else -> ChargingStatus.IDLE
        }
      }
    }
  }

  private companion object {
    /** What the engine says when a phone has nothing to stop charging with. */
    const val NO_CONTROL = "no supported charging control"
  }
}
