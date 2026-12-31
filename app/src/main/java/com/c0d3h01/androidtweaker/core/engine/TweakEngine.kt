package com.c0d3h01.androidtweaker.core.engine

import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.ScriptSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.ArtProgress
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.Tune
import java.io.Closeable
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Runs the bundled engine. Every invocation is serialized and mirrors the
 * current configuration to disk first, so the engine never sees stale switches.
 */
@Singleton
class TweakEngine @Inject constructor(
  private val files: EngineFiles,
  private val tuning: TuningStore,
  private val overrides: ProfileOverridesStore,
  private val selection: ProfileSelectionStore,
  private val ledger: DeviceLedger,
  private val scripts: ScriptSettingsStore,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) {
  private val operations = Mutex()

  /**
   * [confirm] records a successful apply as the user's chosen profile. Smart
   * switching passes false so its temporary choices never replace that base.
   */
  suspend fun run(shell: Shell, command: EngineCommand, fromBoot: Boolean = false, confirm: Boolean = true, onArtProgress: (ArtProgress) -> Unit = {}): EngineResult = withContext(io) {
    run {
      try {
        // Compiling takes many minutes and touches no engine files, so charging rules don't wait for it.
        if (command is EngineCommand.CompileArt) shell.runner.beside { compileArt(it, command, onArtProgress) }
        else operations.withLock { execute(shell, command, fromBoot, confirm) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        EngineResult.failure(e.message ?: e.javaClass.simpleName, System.currentTimeMillis())
      }
    }
  }

  /** A root session runs one command at a time, so slow [work] gets one of its own. */
  private inline fun <T> CommandRunner.beside(work: (CommandRunner) -> T): T {
    val own = separate()
    try {
      return work(own)
    } finally {
      if (own !== this) (own as? Closeable)?.close()
    }
  }

  /**
   * Runs one script that the user started, and passes its output on while it comes. It may take
   * minutes, so nothing else waits for it.
   */
  suspend fun runScript(shell: Shell, command: EngineCommand.RunScript, onLine: (String) -> Unit): EngineResult = withContext(io) {
    val now = System.currentTimeMillis()
    try {
      val stamp = files.stamp()
      val script = operations.withLock { prepare(shell, command, null, null, stamp) }
      val parsed = EngineScript.parse(shell.runner.beside { it.run(script, WATCHED_TIMEOUT, onLine) })
      val result = EngineResult(parsed.exitCode == 0, parsed.exitCode, parsed.output, now)
      if (shell.mode == AccessMode.SHIZUKU) files.record("${shell.mode.name} ${command.args} (exit ${result.exitCode})\n${result.output}")
      result
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      EngineResult.failure(e.message ?: e.javaClass.simpleName, now)
    }
  }

  /** Ends the script that [runScript] runs with this [token]. */
  suspend fun stopScript(shell: Shell, token: String): Boolean = withContext(io) {
    val command = EngineScript.invoke(files.program.path, files.directory.path, EngineCommand.StopScript(token).args, files.stamp(), header = false)
    runCatching { shell.runner.beside { EngineScript.parse(it.run(command, 15_000L)).exitCode == 0 } }.getOrDefault(false)
  }

  private suspend fun compileArt(
    runner: CommandRunner,
    command: EngineCommand.CompileArt,
    onProgress: (ArtProgress) -> Unit,
  ): EngineResult {
    fun runTool(commandLine: String, timeout: Long): EngineScript.Parsed {
      val output = runner.run("$commandLine 2>&1; echo ${EngineScript.EXIT_MARKER}$?", timeout)
      return EngineScript.parse(output)
    }
    val now = System.currentTimeMillis()
    val listing = runTool(if (command.includeSystem) "pm list packages" else "pm list packages -3", 30_000L)
    if (listing.exitCode != 0) return EngineResult.failure(listing.output, now, listing.exitCode)
    val packages = listing.output.lineSequence()
      .filter { it.startsWith("package:") }
      .map { it.removePrefix("package:").trim() }
      .filter { it.matches(Regex("[A-Za-z0-9_]+(?:[.][A-Za-z0-9_]+)*")) }
      .distinct().sorted().toList()
    var progress = ArtProgress(packages.size)
    onProgress(progress)
    val report = mutableListOf<String>()
    for (name in packages) {
      currentCoroutineContext().ensureActive()
      onProgress(progress.copy(packageName = name))
      val result = try {
        runTool("cmd package compile -m ${command.mode.filter} ${EngineScript.quote(name)}", 180_000L)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        return EngineResult.failure((report + "$name: ${e.message}").joinToString("\n"), now)
      }
      val passed = result.exitCode == 0 && result.output.lineSequence().any { it.trim() == "Success" }
      progress = if (passed) progress.copy(completed = progress.completed + 1)
        else progress.copy(failed = progress.failed + 1)
      val line = "ART $name: ${if (passed) "success" else "failed"} · ${result.output.trim().take(400)}"
      report += line
      files.record(line)
      onProgress(progress)
    }
    return EngineResult(progress.failed == 0, if (progress.failed == 0) 0 else 1, report.joinToString("\n"), now)
  }

  private suspend fun execute(shell: Shell, command: EngineCommand, fromBoot: Boolean, confirm: Boolean): EngineResult {
    val now = System.currentTimeMillis()
    val tune = (command as? EngineCommand.Apply)?.tune
    val profile = tune?.profile
    if (fromBoot && (profile == null || !selection.current().canReapply(profile.code))) {
      return EngineResult.failure("Boot reapply disabled or profile changed", now, EngineResult.EXIT_BOOT_REFUSED)
    }
    if (command.requiresRoot && !shell.mode.isRoot) {
      return EngineResult.failure("Root access required", now, EngineResult.EXIT_ROOT_REQUIRED)
    }
    val profileSettings = profile?.let { overrides.current()[it] }
    val profileConf = profileSettings?.copy(cpuCeiling = tune.cpuCeiling ?: profileSettings.cpuCeiling)?.conf(tune.refreshHz)
    val script = prepare(shell, command, profile, profileConf, files.stamp())
    if (fromBoot && profile != null) {
      var authorized = false
      selection.update {
        authorized = it.canReapply(profile.code)
        if (authorized) it.copy(bootApplyPending = true) else it
      }
      if (!authorized) return EngineResult.failure("Boot reapply no longer authorized", now, EngineResult.EXIT_BOOT_REFUSED)
    } else if (profile != null && !confirm && selection.current().bootApplyPending) {
      return EngineResult.failure("Automatic tuning paused after interrupted boot apply", now, EngineResult.EXIT_BOOT_REFUSED)
    }
    val temporary = !confirm && !fromBoot
    if (tune != null && temporary) ledger.update { it.applying(tune) }
    val raw = shell.runner.run(if (command.requiresRoot) EngineScript.requireRoot(script) else script, timeoutFor(command))
    val parsed = EngineScript.parse(raw)
    val result = EngineResult(parsed.exitCode == 0, parsed.exitCode, parsed.output, now)
    if (tune != null && result.ok) {
      val own = !temporary || tune == selection.current().profile?.let { Tune(it) }
      ledger.update { it.applied(tune, own, setsSaver = profileSettings?.has(ProfileGroup.SYSTEM) == true) }
      if (own) selection.update { it.copy(applied = profileSettings, appliedBoot = ledger.boot) }
    }
    // This guards against an apply that crashes the phone. One that finished may run again.
    if (fromBoot && result.ok) {
      selection.update { it.copy(bootApplyPending = false) }
    }
    if (profile != null && result.ok && !fromBoot && confirm) {
      selection.update { it.confirmed(profile, shell.mode) }
    }
    if (shell.mode == AccessMode.SHIZUKU && !command.isRoutine) files.record("${shell.mode.name} ${command.args} (exit ${result.exitCode})\n${result.output}")
    return result
  }

  /** Writes the configuration for the engine, and returns what the shell has to run. */
  private suspend fun prepare(shell: Shell, command: EngineCommand, profile: Profile?, profileConf: String?, stamp: String): String {
    val dir = files.ensure()
    val features = tuning.current().conf() + scripts.current().conf()
    if (shell.mode == AccessMode.SHIZUKU) return stagedScript(command, profile, features, profileConf, stamp)
    if (profile != null) check(files.writeCustom("${profile.commandKey}.conf", profileConf.orEmpty())) { "Could not write profile configuration" }
    check(files.writeCustom("features.conf", features)) { "Could not write feature configuration" }
    return EngineScript.invoke(files.program.path, dir.absolutePath, command.args, stamp, header = !command.isRoutine)
  }

  /** A Shizuku (ADB) shell can run the engine but not read the app's private files, so stage those in a temp dir. */
  private fun stagedScript(command: EngineCommand, profile: Profile?, features: String, profileConf: String?, stamp: String) =
    buildString {
      appendLine(EngineScript.STAGE_PROLOGUE)
      appendLine(EngineScript.writeStagedFile("custom/features.conf", features))
      if (profile != null) appendLine(EngineScript.writeStagedFile("custom/${profile.commandKey}.conf", profileConf.orEmpty()))
      command.script?.let(files::script)?.takeIf { it.isFile }?.let { appendLine(EngineScript.writeStagedFile("custom/scripts/${it.name}", it.readText())) }
      appendLine("cd \"\$MODDIR\" || exit 1")
      append(EngineScript.invoke(files.program.path, ".", command.args, stamp, header = !command.isRoutine))
    }

  /** Engine work can legitimately take minutes; a timeout also ends the root session. */
  private suspend fun timeoutFor(command: EngineCommand): Long = when (command) {
    is EngineCommand.Clean -> 10 * 60_000L
    is EngineCommand.Apply -> 3 * 60_000L + scripts.current().at(ScriptMoment.of(command.profile)).size * SCRIPT_LIMIT
    is EngineCommand.StartScripts -> 60_000L + scripts.current().at(ScriptMoment.START).size * SCRIPT_LIMIT
    EngineCommand.Misc, EngineCommand.Bloat -> 3 * 60_000L
    else -> 90_000L
  }

  companion object {
    /** Bump when the engine changes. Settings and diagnostics show it. */
    const val ENGINE_VERSION = "32"

    /** The engine ends a script after a minute, and one that the user watches after ten. */
    private const val SCRIPT_LIMIT = 65_000L
    private const val WATCHED_TIMEOUT = 11 * 60_000L
  }
}
