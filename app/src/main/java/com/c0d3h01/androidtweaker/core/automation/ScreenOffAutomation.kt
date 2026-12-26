package com.c0d3h01.androidtweaker.core.automation

import android.content.Context
import android.net.ConnectivityManager
import android.os.PowerManager
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.ScreenOffPolicy
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Opted-in screen transitions; separate from charge holds and restoration. */
@Singleton
class ScreenOffAutomation @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val engine: TweakEngine,
  private val access: ShellAccess,
  private val ledger: DeviceLedger,
) {
  suspend fun tick(reading: BatteryReading, previous: BatteryReading?, features: TuningSettings) {
    val changed = previous != null && previous.screenOn != reading.screenOn
    when {
      reading.screenOn -> {
        // "Deep idle now" also ends here for people who use forced doze.
        if (changed && features.forceDoze) ledger.update { it.copy(dozeForced = true) }
        release()
      }
      changed && features.screenAutomation -> screenOff(features)
    }
  }

  /** Undoes what is still in place; whatever fails stays saved for the next tick. */
  suspend fun release() {
    val left = ledger.current()
    if (!left.screenOff) return
    val shell = access.current() ?: return
    ScreenOffPolicy.undo(left).forEach { command ->
      if (engine.run(shell, command).ok) ledger.update { it.undone(command) }
    }
  }

  private suspend fun screenOff(features: TuningSettings) {
    val shell = access.current() ?: return
    var commands = emptyList<EngineCommand>()
    ledger.update { left ->
      ScreenOffPolicy.screenOff(features, left, powerSaverOn(), dataSaverOn()).also { commands = it.commands }.changes
    }
    commands.forEach { engine.run(shell, it) }
  }

  private fun powerSaverOn(): Boolean = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

  private fun dataSaverOn(): Boolean =
    context.getSystemService(ConnectivityManager::class.java)?.restrictBackgroundStatus.let {
      it != null && it != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED
    }
}
