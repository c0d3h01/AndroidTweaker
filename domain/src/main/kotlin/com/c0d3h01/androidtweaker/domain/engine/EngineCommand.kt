package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Resolution

/** Every dispatcher invocation the app makes, typed instead of free-form strings. */
sealed class EngineCommand(val args: String) {
  data class Apply(val profile: Profile) : EngineCommand("apply ${profile.commandKey}")
  data object Feature : EngineCommand("feature")
  data object Charge : EngineCommand("charge")
  data object ChargeReset : EngineCommand("charge reset")
  data object DozeForce : EngineCommand("doze force")
  data object DozeUnforce : EngineCommand("doze unforce")
  /** Deep idle right now, independent of the screen-off "force doze" switch. */
  data object DozeNow : EngineCommand("doze now")
  data class DozeUnlist(val packages: List<String>) : EngineCommand("doze unlist ${packages.joinToString(" ")}")
  data class AppsStandard(val packages: List<String>) : EngineCommand("apps-standard ${packages.joinToString(" ")}")
  data object PhantomReset : EngineCommand("phantom-reset")
  data class SetResolution(val resolution: Resolution) : EngineCommand("resolution ${resolution.key}")
  data class PeakFps(val hz: Int) : EngineCommand("fps $hz")
  data class Clean(val target: CleanTarget) : EngineCommand("clean ${target.key}")
  data object Apps : EngineCommand("apps")
  data object Bloat : EngineCommand("bloat")
  data class Restore(val packageName: String) : EngineCommand("restore $packageName")
  data object BackgroundKill : EngineCommand("bg-kill")
  data class PowerSave(val on: Boolean) : EngineCommand("power-save ${if (on) "on" else "off"}")
  data class DataSaver(val on: Boolean) : EngineCommand("datasaver ${if (on) "on" else "off"}")
  data object Misc : EngineCommand("misc")

  /** Root-only work; Shizuku (ADB) sessions are refused before the shell runs. */
  val requiresRoot: Boolean
    get() = when (this) {
      is Apply, Charge, ChargeReset, Misc -> true
      is Clean -> target.requiresRoot
      else -> false
    }

  /** Package removal acts on user 0 only. */
  val requiresPrimaryUser: Boolean get() = this is Bloat || this is Restore

  override fun toString(): String = args
}

enum class CleanTarget(val key: String, val requiresRoot: Boolean) {
  RAM("ram", true), CACHE("cache", true), LOGS("logs", false), ART("art", false)
}

/** Outcome of one engine run. */
data class EngineResult(
  val ok: Boolean,
  val exitCode: Int,
  val output: String,
  val at: Long,
) {
  companion object {
    const val EXIT_ROOT_REQUIRED = 126
    const val EXIT_BOOT_REFUSED = 125

    fun failure(message: String, at: Long, exitCode: Int = -1) = EngineResult(false, exitCode, message, at)
  }
}
