package com.c0d3h01.androidtweaker.core.scripts

import com.c0d3h01.androidtweaker.core.common.ApplicationScope
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.ScriptSettingsStore
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.core.shell.Shell
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.engine.ApplyReport
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.engine.EngineScript
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One run of a script. [exitCode] is null while it is [running]. */
data class ScriptRun(
  val id: String,
  val lines: List<String> = emptyList(),
  val stopping: Boolean = false,
  val exitCode: Int? = null,
  val report: ApplyReport? = null,
) {
  val running: Boolean get() = exitCode == null
}

/** Runs one script at a time for the user, and goes on when they leave the page. */
@Singleton
class ScriptRunner @Inject constructor(
  @param:ApplicationScope private val scope: CoroutineScope,
  private val engine: TweakEngine,
  private val access: ShellAccess,
  private val controller: TuningController,
  private val selection: ProfileSelectionStore,
) {
  private val mutableRun = MutableStateFlow<ScriptRun?>(null)
  val run: StateFlow<ScriptRun?> = mutableRun.asStateFlow()
  @Volatile private var token = ""

  fun start(id: String) {
    val before = mutableRun.value
    if (before?.running == true || !mutableRun.compareAndSet(before, ScriptRun(id))) return controller.refuse(TuningEvent.Reason.BUSY)
    val own = UUID.randomUUID().toString().also { token = it }
    scope.launch {
      val shell = access.obtain(requireRoot = false)
      if (shell == null) {
        mutableRun.value = null
        return@launch controller.refuse(TuningEvent.Reason.NO_SHELL)
      }
      val result = engine.runScript(shell, EngineCommand.RunScript(id, own, selection.current().profile)) { line ->
        // The last lines of the engine are for the app.
        if (!line.startsWith(EngineScript.EXIT_MARKER) && !line.startsWith("summary: ")) mutableRun.update { it?.copy(lines = (it.lines + line).takeLast(MOST_LINES)) }
      }
      mutableRun.update { run ->
        // A shell that passes nothing on, or a failure before the start: then the result has the words.
        val lines = run?.lines.orEmpty().ifEmpty { result.output.lines().filter { it.isNotBlank() && !it.startsWith("summary: ") }.takeLast(MOST_LINES) }
        ScriptRun(id, lines, exitCode = result.exitCode, report = result.report)
      }
      access.refresh()
    }
  }

  fun stop() {
    if (mutableRun.value?.running != true) return
    mutableRun.update { it?.copy(stopping = true) }
    val own = token
    scope.launch {
      val stopped = access.current()?.let { engine.stopScript(it, own) } == true
      // It may not have started yet, so that the user can press Stop again.
      if (!stopped) mutableRun.update { if (it?.running == true) it.copy(stopping = false) else it }
    }
  }

  private companion object {
    const val MOST_LINES = 500
  }
}

/** The scripts that run after a restart of the phone. If one of them makes it restart again, they stay off. */
@Singleton
class StartScripts @Inject constructor(private val engine: TweakEngine, private val settings: ScriptSettingsStore) {
  suspend fun due(): Boolean = settings.current().let { !it.startPending && it.at(ScriptMoment.START).isNotEmpty() }

  suspend fun run(shell: Shell, profile: Profile?): EngineResult {
    settings.update { it.copy(startPending = true) }
    val result = engine.run(shell, EngineCommand.StartScripts(profile))
    // A bad kernel setting often takes a moment to show.
    delay(SETTLE_MS)
    settings.update { it.copy(startPending = false) }
    return result
  }

  private companion object {
    const val SETTLE_MS = 20_000L
  }
}
