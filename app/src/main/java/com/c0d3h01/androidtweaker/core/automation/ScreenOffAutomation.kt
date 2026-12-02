package com.c0d3h01.androidtweaker.core.automation

import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import javax.inject.Inject
import javax.inject.Singleton

/** Opted-in screen transitions; separate from charge holds and restoration. */
@Singleton
class ScreenOffAutomation @Inject constructor(
  private val engine: TweakEngine,
  private val access: ShellAccess,
) {
  private var dozeApplied = false
  private var powerSaveApplied = false
  private var dataSaverApplied = false

  suspend fun tick(reading: BatteryReading, previous: BatteryReading?, features: TuningSettings) {
    val changed = previous != null && previous.screenOn != reading.screenOn
    when {
      reading.screenOn && (dozeApplied || powerSaveApplied || dataSaverApplied || (changed && features.forceDoze)) ->
        access.current()?.let { screenOn(it, features) }
      !reading.screenOn && changed && features.screenAutomation ->
        access.current()?.let { screenOff(it, features) }
    }
  }

  private suspend fun screenOff(shell: Shell, features: TuningSettings) {
    if (features.forceDoze) dozeApplied = engine.run(shell, EngineCommand.DozeForce).ok
    if (features.killBackground) engine.run(shell, EngineCommand.BackgroundKill)
    if (features.autoPowerSave && !powerSaveApplied) powerSaveApplied = engine.run(shell, EngineCommand.PowerSave(true)).ok
    if (features.autoDataSaver && !dataSaverApplied) dataSaverApplied = engine.run(shell, EngineCommand.DataSaver(true)).ok
  }

  private suspend fun screenOn(shell: Shell, features: TuningSettings) {
    if (dozeApplied || features.forceDoze) dozeApplied = !engine.run(shell, EngineCommand.DozeUnforce).ok
    if (powerSaveApplied) powerSaveApplied = !engine.run(shell, EngineCommand.PowerSave(false)).ok
    if (dataSaverApplied) dataSaverApplied = !engine.run(shell, EngineCommand.DataSaver(false)).ok
  }
}
