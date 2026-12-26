package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import kotlinx.serialization.Serializable

/**
 * What the app changed on the phone and still has to undo. It is saved before
 * each change, because Android can end the process while the change stays.
 */
@Serializable
data class DeviceChanges(
  /** The boot these changes were made in. */
  val boot: Int = 0,
  /** The profile Smart switching put in place of the user's own, or -1. */
  val profileCode: Int = -1,
  /** True while that profile may be only partly applied. */
  val profileUnfinished: Boolean = false,
  /** The refresh rate and CPU limit that an app rule added to it. */
  val appRefreshHz: Int = 0,
  val appCpuCeiling: Int? = null,
  val dozeForced: Boolean = false,
  val powerSaver: Boolean = false,
  val dataSaver: Boolean = false,
  /** The feature switches the phone last received, while newer ones wait. */
  val featuresBefore: TuningSettings? = null,
) {
  val profile: Profile? get() = Profile.fromCode(profileCode)
  val tune: Tune? get() = profile?.let { Tune(it, appRefreshHz, appCpuCeiling) }

  /** A reboot reset the profile, but Android kept the app rule's refresh rate. */
  val refreshLeft: Boolean get() = profile == null && appRefreshHz != 0
  val screenOff: Boolean get() = dozeForced || powerSaver || dataSaver

  /** Something is left that only the monitor undoes. */
  val pending: Boolean get() = screenOff || profile != null || refreshLeft

  /** A reboot resets profiles and forced idle; Android keeps the two savers and the refresh rate. */
  fun inBoot(current: Int): DeviceChanges =
    if (current == boot) this
    else copy(boot = current, profileCode = -1, profileUnfinished = false, appCpuCeiling = null, dozeForced = false)

  fun applying(temporary: Tune): DeviceChanges = copy(
    profileCode = temporary.profile.code,
    profileUnfinished = true,
    appRefreshHz = temporary.refreshHz,
    appCpuCeiling = temporary.cpuCeiling,
  )

  /** [setsSaver]: the profile chose the Battery Saver state, so it is no longer ours to undo. */
  fun applied(tune: Tune, own: Boolean, setsSaver: Boolean): DeviceChanges = copy(
    profileCode = if (own) -1 else tune.profile.code,
    profileUnfinished = false,
    appRefreshHz = if (own) 0 else tune.refreshHz,
    appCpuCeiling = if (own) null else tune.cpuCeiling,
    powerSaver = powerSaver && !setsSaver,
  )

  fun undone(command: EngineCommand): DeviceChanges = when (command) {
    EngineCommand.DozeUnforce -> copy(dozeForced = false)
    EngineCommand.AppRefreshReset -> copy(appRefreshHz = 0)
    EngineCommand.PowerSave(false) -> copy(powerSaver = false)
    EngineCommand.DataSaver(false) -> copy(dataSaver = false)
    else -> this
  }
}

/** What to run when the screen turns off, and how to undo it. */
object ScreenOffPolicy {
  /** Save [changes] first, then run [commands]. */
  data class Plan(val changes: DeviceChanges, val commands: List<EngineCommand>)

  /** A saver that is already on belongs to the user or a profile, so it is left alone. */
  fun screenOff(features: TuningSettings, changes: DeviceChanges, powerSaverOn: Boolean, dataSaverOn: Boolean): Plan {
    val powerSaver = features.autoPowerSave && !powerSaverOn
    val dataSaver = features.autoDataSaver && !dataSaverOn
    return Plan(
      changes.copy(
        dozeForced = changes.dozeForced || features.forceDoze,
        powerSaver = changes.powerSaver || powerSaver,
        dataSaver = changes.dataSaver || dataSaver,
      ),
      buildList {
        if (features.forceDoze) add(EngineCommand.DozeForce)
        if (features.killBackground) add(EngineCommand.BackgroundKill)
        if (powerSaver) add(EngineCommand.PowerSave(true))
        if (dataSaver) add(EngineCommand.DataSaver(true))
      },
    )
  }

  fun undo(changes: DeviceChanges): List<EngineCommand> = buildList {
    if (changes.dozeForced) add(EngineCommand.DozeUnforce)
    if (changes.powerSaver) add(EngineCommand.PowerSave(false))
    if (changes.dataSaver) add(EngineCommand.DataSaver(false))
  }
}
