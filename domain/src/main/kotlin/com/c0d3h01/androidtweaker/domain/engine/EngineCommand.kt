package com.c0d3h01.androidtweaker.domain.engine

import com.c0d3h01.androidtweaker.domain.measure.asked
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.SleepCounters
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import kotlinx.serialization.Serializable

/** Every engine invocation the app makes, typed instead of free-form strings. */
sealed class EngineCommand(val args: String) {
  /** The rate and the CPU limit come from an app rule and reach the engine in the profile's conf file. */
  data class Apply(val profile: Profile, val refreshHz: Int = 0, val cpuCeiling: Int? = null) : EngineCommand("apply ${profile.commandKey}") {
    constructor(tune: Tune) : this(tune.profile, tune.refreshHz, tune.cpuCeiling)

    val tune: Tune get() = Tune(profile, refreshHz, cpuCeiling)
  }
  /** Puts the user's refresh rate back after an app rule. */
  data object AppRefreshReset : EngineCommand("app-fps-reset")
  data object Feature : EngineCommand("feature")
  data object Charge : EngineCommand("charge")
  data object ChargeReset : EngineCommand("charge reset")
  data object DozeForce : EngineCommand("doze force")
  data object DozeUnforce : EngineCommand("doze unforce")
  /** Deep idle right now, independent of the screen-off "force doze" switch. */
  data object DozeNow : EngineCommand("doze now")
  data class DozeUnlist(val packages: List<String>) : EngineCommand("doze unlist ${packages.joinToString(" ")}")
  data class AppsStandard(val packages: List<String>) : EngineCommand("apps-standard ${packages.joinToString(" ")}")
  data class AppsUnscale(val packages: List<String>) : EngineCommand("apps-unscale ${packages.joinToString(" ")}")
  data object ThrottleRestore : EngineCommand("throttle on")
  data object GpuUnlock : EngineCommand("gpu-lock off")
  data object LogsRestore : EngineCommand("logs-restore")
  data object ScanOff : EngineCommand("scan off")
  data object WifiAwakeOff : EngineCommand("wifi-awake off")
  data object DoubleTapOff : EngineCommand("double-tap off")
  data object LowMemoryDefault : EngineCommand("low-memory default")
  data object PhantomReset : EngineCommand("phantom-reset")
  data class SetResolution(val resolution: Resolution) : EngineCommand("resolution ${resolution.key}")
  data class PeakFps(val hz: Int) : EngineCommand("fps $hz")
  data class Clean(val target: CleanTarget) : EngineCommand("clean ${target.key}")
  data class CompileArt(val mode: ArtMode, val includeSystem: Boolean) : EngineCommand("compile-art")
  data object Apps : EngineCommand("apps")
  /** Asks Android about the chosen apps. [AppMode.parse] reads the answer. */
  data object AppModes : EngineCommand("app-modes")
  data object Bloat : EngineCommand("bloat")
  data class Restore(val packageName: String) : EngineCommand("restore $packageName")
  /** What each app used in the background. [SleepCounters.parse] reads the answer. */
  data object Drain : EngineCommand("drain")
  data class Sleep(val packages: List<String>) : EngineCommand("sleep ${packages.joinToString(" ")}")
  data class DeepSleep(val packages: List<String>) : EngineCommand("deep-sleep ${packages.joinToString(" ")}")
  data class Wake(val packages: List<String>) : EngineCommand("wake ${packages.joinToString(" ")}")
  data object BackgroundKill : EngineCommand("bg-kill")
  data class PowerSave(val on: Boolean) : EngineCommand("power-save ${if (on) "on" else "off"}")
  data class DataSaver(val on: Boolean) : EngineCommand("datasaver ${if (on) "on" else "off"}")
  data object Misc : EngineCommand("misc")
  /** Runs one script of the user. [StopScript] with the same [token] ends it. */
  data class RunScript(val id: String, val token: String, val profile: Profile? = null) :
    EngineCommand(listOfNotNull("run", id, token, profile?.commandKey).joinToString(" "))
  data class StopScript(val token: String) : EngineCommand("stop $token")
  /** Puts back what a script changed, as far as the engine saw it. */
  data class UndoScript(val id: String) : EngineCommand("undo $id")
  /** The scripts that the user wants after a restart. */
  data class StartScripts(val profile: Profile? = null) : EngineCommand(listOfNotNull("boot-scripts", profile?.commandKey).joinToString(" "))

  /** Root-only work; Shizuku (ADB) sessions are refused before the shell runs. */
  val requiresRoot: Boolean
    get() = when (this) {
      is Apply, AppRefreshReset, Charge, ChargeReset, ThrottleRestore, GpuUnlock, LogsRestore, Misc, is UndoScript, is StartScripts -> true
      is Clean -> target.requiresRoot
      else -> false
    }

  /** The script that this command may run, so that a shell which can't read the app's files gets it too. */
  val script: String?
    get() = when (this) {
      is RunScript -> id
      is Clean -> "clean-${target.key}"
      else -> null
    }

  /** The app repeats these by itself; the engine logs them only when they change something. */
  val isRoutine: Boolean get() = this == Charge || this == AppModes || this == Drain

  /** Package removal acts on user 0 only. */
  val requiresPrimaryUser: Boolean get() = this is Bloat || this is Restore

  override fun toString(): String = args

  companion object {
    /** The commands without a value that Rust asks for by their text. A function, because the objects need this class first. */
    private fun plain() = listOf(
      DozeForce, DozeUnforce, BackgroundKill, PowerSave(true), PowerSave(false), DataSaver(true), DataSaver(false), ThrottleRestore,
      GpuUnlock, LogsRestore, ScanOff, WifiAwakeOff, DoubleTapOff, LowMemoryDefault, PhantomReset,
    )

    /** The command with this text. */
    internal fun of(args: String): EngineCommand {
      fun after(name: String) = args.removePrefix(name).takeIf { it != args }
      after("resolution ")?.let { return SetResolution(Resolution.fromKey(it)) }
      after("fps ")?.let { return PeakFps(it.toInt()) }
      after("doze unlist ")?.let { return DozeUnlist(it.split(' ')) }
      after("apps-unscale ")?.let { return AppsUnscale(it.split(' ')) }
      after("apps-standard ")?.let { return AppsStandard(it.split(' ')) }
      return plain().first { it.args == args }
    }
  }
}

enum class ArtMode(val filter: String) {
  PROFILE_GUIDED("speed-profile"),
  SPEED("speed"),
  VERIFY("verify"),
}

data class ArtProgress(
  val total: Int,
  val completed: Int = 0,
  val failed: Int = 0,
  val packageName: String? = null,
) {
  val pending: Int get() = total - completed - failed
}

enum class CleanTarget(val key: String, val requiresRoot: Boolean) {
  RAM("ram", true), CACHE("cache", true), LOGS("logs", false), TRIM("trim", true), ART("art", false)
}

/**
 * What an apply measured on the device, from the engine's closing
 * `summary: written=N unchanged=N missing=N failed=N` line.
 */
@Serializable
data class ApplyReport(val written: Int, val unchanged: Int, val missing: Int, val failed: Int) {
  /** Nodes this device exposes for the selected groups. */
  val supported: Int get() = written + unchanged + failed

  companion object {
    /** The last summary in [output] (a profile apply prints one), or null for engines before 10. */
    fun parse(output: String): ApplyReport? = output.asked("applyReport")
  }
}

/** Outcome of one engine run. */
data class EngineResult(
  val ok: Boolean,
  val exitCode: Int,
  val output: String,
  val at: Long,
) {
  val report: ApplyReport? get() = ApplyReport.parse(output)

  companion object {
    const val EXIT_ROOT_REQUIRED = 126
    const val EXIT_BOOT_REFUSED = 125

    fun failure(message: String, at: Long, exitCode: Int = -1) = EngineResult(false, exitCode, message, at)
  }
}
