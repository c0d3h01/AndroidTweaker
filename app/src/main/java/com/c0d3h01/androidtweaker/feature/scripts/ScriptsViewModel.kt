package com.c0d3h01.androidtweaker.feature.scripts

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.Sharing
import com.c0d3h01.androidtweaker.core.data.store.ScriptSettingsStore
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.scripts.Imported
import com.c0d3h01.androidtweaker.core.scripts.ScriptLibrary
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.ScriptRun
import com.c0d3h01.androidtweaker.core.scripts.ScriptRunner
import com.c0d3h01.androidtweaker.core.scripts.ScriptShelf
import com.c0d3h01.androidtweaker.core.scripts.TweakScript
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings
import com.c0d3h01.androidtweaker.domain.scripts.ScriptText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScriptsUiState(
  val mode: AccessMode = AccessMode.NONE,
  /** Null until it was read. */
  val shelf: ScriptShelf? = null,
  val settings: ScriptSettings = ScriptSettings(),
  val run: ScriptRun? = null,
)

/** What the user wants to do with a script that they have not agreed to yet. */
sealed interface ScriptWish {
  data object Run : ScriptWish
  data class At(val moment: ScriptMoment) : ScriptWish
  /** [text] replaces a script that runs by itself. */
  data class Save(val text: String) : ScriptWish
}

/** A question before [wish], with what the engine found. */
data class ScriptQuestion(val wish: ScriptWish, val review: ScriptReview?)

/** One script with its text. */
data class ScriptPage(
  val script: TweakScript,
  val text: String,
  /** Null while the engine reads it, or when it can't. */
  val review: ScriptReview? = null,
  val undoable: Boolean = false,
  val question: ScriptQuestion? = null,
)

sealed interface ScriptEvent {
  /** [edit]: with its text open. */
  data class Open(val id: String, val edit: Boolean = false) : ScriptEvent
  data class Say(@param:StringRes val text: Int, val good: Boolean, val name: String = "") : ScriptEvent
}

interface ScriptsActions {
  fun create(name: String, about: String)
  fun scriptFor(tool: String)
  fun deleteTool(name: String)
  fun resumeStart()
}

interface ScriptActions {
  fun run()
  fun stop()
  fun undo()
  fun setMoment(moment: ScriptMoment, on: Boolean)
  fun save(text: String)
  /** The answer to a [ScriptQuestion]. */
  fun answer(yes: Boolean)
  /** Removes the user's text: the original comes back, or the script is gone. */
  fun delete()
  fun share()
}

@HiltViewModel
class ScriptsViewModel @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val library: ScriptLibrary,
  private val runner: ScriptRunner,
  private val settings: ScriptSettingsStore,
  private val controller: TuningController,
  access: ShellAccess,
) : ViewModel(), ScriptsActions, ScriptActions {
  val state: StateFlow<ScriptsUiState> = combine(access.mode, library.shelf, settings.data, runner.run) { mode, shelf, choices, run -> ScriptsUiState(mode, shelf, choices, run) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScriptsUiState(access.mode.value, library.shelf.value, run = runner.run.value))

  private val mutablePage = MutableStateFlow<ScriptPage?>(null)
  val page: StateFlow<ScriptPage?> = mutablePage.asStateFlow()

  private val mutableEvents = MutableSharedFlow<ScriptEvent>(extraBufferCapacity = 4)
  val events: SharedFlow<ScriptEvent> = mutableEvents.asSharedFlow()

  private var opened: String? = null

  init {
    viewModelScope.launch { library.refresh() }
  }

  // The list

  override fun create(name: String, about: String) = add {
    val title = name.trim().ifEmpty { context.getString(R.string.scripts_new) }
    ScriptEvent.Open(library.create(title, ScriptText.template(title, about.ifBlank { context.getString(R.string.script_default_about) })), edit = true)
  }

  override fun scriptFor(tool: String) = add {
    ScriptEvent.Open(library.create(tool, ScriptText.toolTemplate(tool, context.getString(R.string.tool_script_about, tool))), edit = true)
  }

  fun import(uri: Uri) = add {
    when (val result = library.import(uri)) {
      is Imported.Script -> ScriptEvent.Open(result.id).also { mutableEvents.tryEmit(ScriptEvent.Say(R.string.script_imported, true)) }
      is Imported.Program -> ScriptEvent.Say(if (result.fits) R.string.script_import_program else R.string.script_import_misfit, result.fits, result.name)
      is Imported.Refused -> ScriptEvent.Say(
        when (result.reason) {
          Imported.Reason.UNREADABLE -> R.string.script_import_unreadable
          Imported.Reason.NOT_A_SCRIPT -> R.string.script_import_not_script
          Imported.Reason.TOO_LARGE -> R.string.script_import_too_large
          Imported.Reason.BAD_NAME -> R.string.script_import_bad_name
          Imported.Reason.NAME_TAKEN -> R.string.script_import_name_taken
        },
        good = false,
      )
    }
  }

  private fun add(work: suspend () -> ScriptEvent) {
    viewModelScope.launch {
      mutableEvents.tryEmit(try { work() } catch (_: IOException) { ScriptEvent.Say(R.string.script_import_unreadable, false) })
    }
  }

  override fun deleteTool(name: String) {
    viewModelScope.launch { library.deleteTool(name) }
  }

  override fun resumeStart() {
    viewModelScope.launch { settings.update { it.copy(startPending = false) } }
  }

  // One script

  /** Shows the script [id], and follows its text and its runs. */
  fun open(id: String) {
    if (opened == id) return
    opened = id
    viewModelScope.launch {
      library.shelf.map { it?.get(id) }.distinctUntilChanged().collectLatest { script ->
        val text = if (script == null) null else library.text(id)
        if (script == null || text == null) {
          mutablePage.value = null
          return@collectLatest
        }
        mutablePage.value = ScriptPage(script, text, undoable = library.undoable(id))
        val review = library.review(text)
        change { it.copy(review = review) }
      }
    }
    // A script that ran, and an undo, change what can be undone.
    viewModelScope.launch { runner.run.map { it?.running }.distinctUntilChanged().collect { change { page -> page.copy(undoable = library.undoable(id)) } } }
    viewModelScope.launch { controller.state.map { it.busy }.distinctUntilChanged().collect { change { page -> page.copy(undoable = library.undoable(id)) } } }
  }

  private inline fun change(change: (ScriptPage) -> ScriptPage) {
    mutablePage.value = change(mutablePage.value ?: return)
  }

  override fun run() = wish(ScriptWish.Run)

  override fun setMoment(moment: ScriptMoment, on: Boolean) {
    if (on) return wish(ScriptWish.At(moment))
    val id = page.value?.script?.id ?: return
    viewModelScope.launch { settings.update { it.with(id, moment, false) } }
  }

  /** Asks only when the text runs by itself. Else the question comes before its first run. */
  override fun save(text: String) {
    val script = page.value?.script ?: return
    val clean = ScriptText.clean(text)
    viewModelScope.launch {
      val active = script.origin == ScriptOrigin.MODE || settings.current()[script.id].runs.isNotEmpty()
      if (active) ask(ScriptWish.Save(clean), clean) else store(script.id, clean)
    }
  }

  private suspend fun store(id: String, text: String) {
    val saved = try {
      library.save(id, text)
      true
    } catch (_: IOException) {
      false
    }
    mutableEvents.tryEmit(if (saved) ScriptEvent.Say(R.string.script_saved, true) else ScriptEvent.Say(R.string.script_import_unreadable, false))
  }

  private fun wish(wish: ScriptWish) {
    val now = page.value ?: return
    viewModelScope.launch {
      val agreed = !now.script.foreign || settings.current()[now.script.id].approved == now.script.hash
      if (agreed && now.review?.mistake == null) fulfil(now.script, wish) else ask(wish, now.text)
    }
  }

  private suspend fun ask(wish: ScriptWish, text: String) {
    val review = library.review(text)
    change { it.copy(question = ScriptQuestion(wish, review)) }
  }

  override fun answer(yes: Boolean) {
    val now = page.value ?: return
    val question = now.question ?: return
    change { it.copy(question = null) }
    if (!yes || question.review?.mistake != null) return
    viewModelScope.launch {
      val text = (question.wish as? ScriptWish.Save)?.text ?: now.text
      settings.update { it.approve(now.script.id, ScriptText.hash(text)) }
      fulfil(now.script, question.wish)
    }
  }

  private suspend fun fulfil(script: TweakScript, wish: ScriptWish) {
    when (wish) {
      ScriptWish.Run -> runner.start(script.id)
      is ScriptWish.At -> settings.update { it.with(script.id, wish.moment, true) }
      is ScriptWish.Save -> store(script.id, wish.text)
    }
  }

  override fun stop() = runner.stop()

  override fun undo() {
    page.value?.let { controller.run(EngineCommand.UndoScript(it.script.id)) }
  }

  override fun delete() {
    val script = page.value?.script ?: return
    viewModelScope.launch {
      // First, so that no mode looks for a script that is gone.
      if (script.origin == ScriptOrigin.OWN) settings.update { it.forget(script.id) }
      library.delete(script.id)
    }
  }

  override fun share() {
    page.value?.let { Sharing.shareText(context, "${it.script.id}.sh", "application/x-sh", it.text, it.script.name) }
  }
}
