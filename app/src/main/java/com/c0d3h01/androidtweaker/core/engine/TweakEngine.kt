package com.c0d3h01.androidtweaker.core.engine

import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.shell.CommandRunner
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.ArtProgress
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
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
        if (command is EngineCommand.CompileArt) {
          // A root session runs one command at a time, so compiling gets its own.
          val own = shell.runner.separate()
          try {
            compileArt(own, command, onArtProgress)
          } finally {
            if (own !== shell.runner) (own as? Closeable)?.close()
          }
        } else operations.withLock { execute(shell, command, fromBoot, confirm) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        EngineResult.failure(e.message ?: e.javaClass.simpleName, System.currentTimeMillis())
      }
    }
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
    val dir = files.ensure()
    val stamp = files.stamp()
    val features = tuning.current().conf()
    val profileSettings = profile?.let { overrides.current()[it] }
    val profileConf = profileSettings?.copy(cpuCeiling = tune.cpuCeiling ?: profileSettings.cpuCeiling)?.conf(tune.refreshHz)
    val staged = shell.mode == AccessMode.SHIZUKU
    val script = if (staged) {
      stagedScript(command, profile, features, profileConf, stamp)
    } else {
      if (profile != null) check(files.writeCustom("${profile.commandKey}.conf", profileConf.orEmpty())) { "Could not write profile configuration" }
      check(files.writeCustom("features.conf", features)) { "Could not write feature configuration" }
      EngineScript.invoke(files.program.path, dir.absolutePath, command.args, stamp, header = !command.isRoutine)
    }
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
    if (staged) files.record("${shell.mode.name} ${command.args} (exit ${result.exitCode})\n${result.output}")
    return result
  }

  /** A Shizuku (ADB) shell can run the engine but not read the app's private files, so stage those in a temp dir. */
  private fun stagedScript(command: EngineCommand, profile: Profile?, features: String, profileConf: String?, stamp: String) =
    buildString {
      appendLine(EngineScript.STAGE_PROLOGUE)
      appendLine(EngineScript.writeStagedFile("custom/features.conf", features))
      if (profile != null) appendLine(EngineScript.writeStagedFile("custom/${profile.commandKey}.conf", profileConf.orEmpty()))
      appendLine("cd \"\$MODDIR\" || exit 1")
      append(EngineScript.invoke(files.program.path, ".", command.args, stamp))
    }

  /** Engine work can legitimately take minutes; a timeout also ends the root session. */
  private fun timeoutFor(command: EngineCommand): Long = when (command) {
    is EngineCommand.Clean -> 10 * 60_000L
    is EngineCommand.Apply, EngineCommand.Misc, EngineCommand.Bloat -> 3 * 60_000L
    else -> 90_000L
  }

  companion object {
    /** Bump when the engine changes. Settings and diagnostics show it. */
    const val ENGINE_VERSION = "20"
  }
}
