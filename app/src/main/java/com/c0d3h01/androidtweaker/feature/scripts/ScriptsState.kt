package com.c0d3h01.androidtweaker.feature.scripts

import androidx.annotation.StringRes
import com.c0d3h01.androidtweaker.core.scripts.ScriptRun
import com.c0d3h01.androidtweaker.core.scripts.ScriptShelf
import com.c0d3h01.androidtweaker.core.scripts.TweakScript
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.domain.scripts.ScriptSettings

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
