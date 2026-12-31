package com.c0d3h01.androidtweaker.feature.scripts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.ScriptRun
import com.c0d3h01.androidtweaker.domain.logs.LogQuery
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptReview
import com.c0d3h01.androidtweaker.domain.scripts.ScriptText
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.Sub
import com.c0d3h01.androidtweaker.ui.components.page.pageEnd
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.LogText
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.body
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** What the engine answers when it ended a script itself. */
private const val TIMED_OUT = 124
private const val STOPPED = 143

/** More text than this is too much for a text field. It still runs. */
private const val MOST_EDITABLE = 64 * 1024
private const val MOST_FILES = 12

/** The log has the others. */
private const val MOST_LINES = 60

@Composable
fun ScriptScreen(id: String, edit: Boolean, onBack: () -> Unit, onOpen: (Route) -> Unit, model: ScriptsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val page by model.page.collectAsStateWithLifecycle()
  LaunchedEffect(id) { model.open(id) }
  ScriptEvents(model, onOpen)
  val gone = state.shelf?.let { it[id] == null } == true
  LaunchedEffect(gone) { if (gone) onBack() }
  page?.let { ScriptContent(it, state, model, onBack, edit) }
}

/** One script: what it says about itself, what the engine found in it, its runs and its text. */
@Composable
internal fun ScriptContent(page: ScriptPage, state: ScriptsUiState, model: ScriptActions, onBack: () -> Unit, edit: Boolean = false) {
  var editing by rememberSaveable { mutableStateOf(edit) }
  var saving by remember { mutableStateOf(false) }
  LaunchedEffect(page.script.hash) {
    if (saving) editing = false
    saving = false
  }
  if (editing) {
    ScriptEditor(
      page.script.name, page.text, onClose = { editing = false },
      onSave = { text ->
        if (ScriptText.clean(text) == page.text) editing = false else {
          saving = true
          model.save(text)
        }
      },
    )
  } else {
    ScriptDetails(page, state, model, onBack) { editing = true }
  }
  page.question?.let { QuestionSheet(it, page, model) { editing = true } }
}

@Composable
private fun ScriptDetails(page: ScriptPage, state: ScriptsUiState, model: ScriptActions, onBack: () -> Unit, onEdit: () -> Unit) {
  val script = page.script
  var remove by remember { mutableStateOf(false) }
  val run = state.run?.takeIf { it.id == script.id }
  val long = page.text.length > MOST_EDITABLE
  val lines = remember(page.text) { page.text.trimEnd().lines() }
  Page(script.name, onBack = onBack, actions = { RoundButton(Icons.Share, stringResource(R.string.action_share), onClick = model::share) }) {
    script.about?.let { item(key = "about") { Sub(it) } }
    page.review?.mistake?.let { mistake ->
      item(key = "mistake") { Note(stringResource(R.string.script_mistake), stringResource(R.string.script_mistake_body, mistake), action = if (long) null else stringResource(R.string.script_edit), onAction = onEdit) }
    }
    if (script.origin == ScriptOrigin.MODE) {
      item(key = "mode") { Note(stringResource(R.string.script_mode_note), stringResource(R.string.script_mode_note_body), icon = Icons.Info) }
    } else {
      item(key = "run") {
        if (run?.running == true) {
          PetalButton(stringResource(if (run.stopping) R.string.script_stopping else R.string.script_stop), Modifier.padding(bottom = 26.dp), Weight.DANGER, busy = run.stopping, onClick = model::stop)
        } else {
          PetalButton(
            stringResource(if (run == null) R.string.script_run else R.string.script_run_again), Modifier.padding(bottom = 26.dp),
            enabled = page.review?.mistake == null && state.run?.running != true, onClick = model::run,
          )
        }
      }
    }
    if (run != null) output(run)
    if (page.undoable && run?.running != true) item(key = "undo") {
      Section { ActionRow(stringResource(R.string.script_undo), description = stringResource(R.string.script_undo_desc), icon = Icons.Undo, onClick = model::undo) }
    }
    if (script.origin != ScriptOrigin.MODE) item(key = "when") {
      Section(stringResource(R.string.script_when), foot = stringResource(R.string.script_when_foot)) {
        ScriptMoment.entries.forEach { moment ->
          SwitchRow(moment.name(), state.settings.runs(script.id, moment), { model.setMoment(moment, it) }, enabled = state.mode.isRoot)
        }
      }
    }
    page.review?.let { review -> item(key = "finds") { Finds(review) } }
    item(key = "text") {
      Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.script_text), Modifier.weight(1f).semantics { heading() }, style = Type.section)
        if (!long) WordButton(stringResource(R.string.script_edit), onClick = onEdit)
      }
      if (long) Foot(stringResource(R.string.script_too_long), Modifier.padding(bottom = 10.dp))
    }
    itemsIndexed(lines, key = { index, _ -> "line$index" }) { index, line -> CodeLine(index + 1, line, lines.size) }
    if (script.foreign) item(key = "remove") {
      Section(modifier = Modifier.padding(top = 26.dp)) {
        ActionRow(stringResource(if (script.edited) R.string.script_restore else R.string.script_delete), icon = null, danger = true, enabled = run?.running != true) { remove = true }
      }
    } else pageEnd()
  }
  if (remove) RemoveQuestion(page, { remove = false }, model::delete)
}

private fun LazyListScope.output(run: ScriptRun) {
  item(key = "output") {
    Section(stringResource(R.string.script_output)) {
      if (run.lines.isEmpty() && !run.running) Foot(stringResource(R.string.script_output_none))
      SelectionContainer { Column { remember(run.lines) { LogQuery.rate(run.lines.takeLast(MOST_LINES)) }.forEach { LogText(it) } } }
      run.exitCode?.let { code ->
        Text(
          ended(run, code), Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
          style = Type.strong, color = if (code == 0) LocalPaint.current.mode.text else LocalPaint.current.bad,
        )
      }
    }
  }
}

@Composable
private fun ended(run: ScriptRun, code: Int): String {
  val report = run.report
  return when {
    code == STOPPED -> stringResource(R.string.script_stopped)
    code == TIMED_OUT -> stringResource(R.string.script_timed_out)
    code != 0 -> stringResource(R.string.script_failed, code)
    report != null && report.written + report.unchanged > 0 -> stringResource(R.string.script_done_report, report.written, report.unchanged)
    else -> stringResource(R.string.script_done)
  }
}

/** The risks with their lines, and the kernel files. */
@Composable
private fun Finds(review: ScriptReview) = Section(stringResource(R.string.script_finds)) {
  review.program?.let { Foot(stringResource(R.string.script_program, it)) }
  Risks(review)
  if (review.files.isNotEmpty()) {
    val more = review.files.size - MOST_FILES
    Foot(stringResource(R.string.script_files))
    review.files.take(MOST_FILES).forEach { Text(it, Modifier.padding(vertical = 3.dp), style = Type.code) }
    if (more > 0) Foot(pluralStringResource(R.plurals.script_files_more, more, more))
  }
}

@Composable
private fun Risks(review: ScriptReview) {
  if (review.risks.isEmpty()) Foot(stringResource(R.string.script_finds_none), Modifier.padding(bottom = 6.dp))
  review.risks.forEach { (risk, line) ->
    InfoRow(stringResource(risk.label), stringResource(R.string.script_line, line), description = stringResource(risk.body), color = LocalPaint.current.bad)
  }
}

/** One line of a script, with its number. */
@Composable
private fun CodeLine(number: Int, line: String, count: Int) {
  val paint = LocalPaint.current
  val wide = (count.toString().length * 8 + 12) * LocalDensity.current.fontScale
  Row(Modifier.fillMaxWidth()) {
    Text("$number", Modifier.width(wide.dp).padding(end = 12.dp).clearAndSetSemantics {}, style = Type.code, color = paint.ink3, textAlign = TextAlign.End, maxLines = 1)
    Text(line, Modifier.weight(1f), style = Type.code, color = if (line.trimStart().startsWith("#")) paint.ink2 else paint.ink)
  }
}

/** Before a text that the user didn't agree to yet runs: what it touches. */
@Composable
private fun QuestionSheet(question: ScriptQuestion, page: ScriptPage, model: ScriptActions, onFix: () -> Unit) {
  val mistake = question.review?.mistake
  val save = question.wish is ScriptWish.Save
  var agreed by remember { mutableStateOf(false) }
  Sheet(
    stringResource(
      when (question.wish) {
        ScriptWish.Run -> R.string.script_ask_run
        is ScriptWish.At -> R.string.script_ask_moment
        is ScriptWish.Save -> R.string.script_ask_save
      },
    ),
    onDismiss = { model.answer(agreed) },
    foot = {
      if (mistake != null) PetalButton(stringResource(R.string.script_ask_fix)) { close(onFix) }
      else PetalButton(stringResource(if (question.wish == ScriptWish.Run) R.string.script_run else if (save) R.string.script_save else R.string.script_ask_allow)) {
        agreed = true
        close()
      }
    },
  ) {
    if (mistake != null) return@Sheet Lead(stringResource(R.string.script_mistake_body, mistake))
    Lead(stringResource(R.string.script_ask_root))
    if (save && page.script.origin == ScriptOrigin.MODE) Lead(stringResource(R.string.script_ask_mode))
    question.review?.let { Finds(it) }
  }
}

@Composable
private fun RemoveQuestion(page: ScriptPage, onDismiss: () -> Unit, onRemove: () -> Unit) {
  val edited = page.script.edited
  Ask(
    if (edited) stringResource(R.string.script_restore_title) else stringResource(R.string.script_delete_title, page.script.name),
    stringResource(if (edited) R.string.script_restore_body else R.string.script_delete_body), onDismiss,
  ) { close ->
    PetalButton(stringResource(if (edited) R.string.script_restore else R.string.script_delete_short), weight = Weight.SOLID_DANGER, height = 50.dp) { close(onRemove) }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
  }
}
