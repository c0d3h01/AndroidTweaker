package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.domain.measure.asked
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
  fun inBoot(current: Int): DeviceChanges = Boot(this, current).asked("changesInBoot")

  fun applying(temporary: Tune): DeviceChanges = Applying(this, temporary).asked("changesApplying")

  /** [setsSaver]: the profile chose the Battery Saver state, so it is no longer ours to undo. */
  fun applied(tune: Tune, own: Boolean, setsSaver: Boolean): DeviceChanges = Applied(this, tune, own, setsSaver).asked("changesApplied")

  fun undone(command: EngineCommand): DeviceChanges = Undone(this, command.args).asked("changesUndone")
}

// The rules are in Rust, in `measure/src/engine.rs`. It knows a command by its text.

@Serializable
private data class Boot(val changes: DeviceChanges, val boot: Int)

@Serializable
private data class Applying(val changes: DeviceChanges, val tune: Tune)

@Serializable
private data class Applied(val changes: DeviceChanges, val tune: Tune, val own: Boolean, val setsSaver: Boolean)

@Serializable
private data class Undone(val changes: DeviceChanges, val command: String)

@Serializable
private data class ScreenOff(val features: TuningSettings, val changes: DeviceChanges, val powerSaverOn: Boolean, val dataSaverOn: Boolean)

@Serializable
private data class ScreenOffPlan(val changes: DeviceChanges, val commands: List<String>)

/** What to run when the screen turns off, and how to undo it. */
object ScreenOffPolicy {
  /** Save [changes] first, then run [commands]. */
  data class Plan(val changes: DeviceChanges, val commands: List<EngineCommand>)

  /** A saver that is already on belongs to the user or a profile, so it is left alone. */
  fun screenOff(features: TuningSettings, changes: DeviceChanges, powerSaverOn: Boolean, dataSaverOn: Boolean): Plan {
    val plan: ScreenOffPlan = ScreenOff(features, changes, powerSaverOn, dataSaverOn).asked("screenOff")
    return Plan(plan.changes, plan.commands.map(EngineCommand::of))
  }

  fun undo(changes: DeviceChanges): List<EngineCommand> = changes.asked<_, List<String>>("changesUndo").map(EngineCommand::of)
}
