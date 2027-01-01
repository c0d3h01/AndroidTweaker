package com.c0d3h01.androidtweaker.feature.scripts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.ScriptRun
import com.c0d3h01.androidtweaker.domain.logs.LogQuery
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.domain.scripts.ScriptText
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.CheckChips
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.Sub
import com.c0d3h01.androidtweaker.ui.components.page.pageEnd
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.LogText
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

/** What the engine answers when it ended a script itself. */
private const val TIMED_OUT = 124
private const val STOPPED = 143

/** More text than this is too much for a text field. It still runs. */
private const val MOST_EDITABLE = 64 * 1024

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
          PetalButton(stringResource(if (run.stopping) R.string.script_stopping else R.string.script_stop), Modifier.padding(bottom = PAGE_END), Weight.DANGER, busy = run.stopping, onClick = model::stop)
        } else {
          PetalButton(
            stringResource(if (run == null) R.string.script_run else R.string.script_run_again), Modifier.padding(bottom = PAGE_END),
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
        Locked(Need.ROOT.unmet(state.mode)) {
          CheckChips(stringResource(R.string.script_when), ScriptMoment.entries, { state.settings.runs(script.id, it) }, { it.short() }, model::setMoment, enabled = state.mode.isRoot)
        }
      }
    }
    page.review?.let { review -> item(key = "finds") { Finds(review) } }
    item(key = "text") {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.script_text), Modifier.weight(1f).semantics { heading() }, style = Type.section)
        if (!long) WordButton(stringResource(R.string.script_edit), onClick = onEdit)
      }
      if (long) Foot(stringResource(R.string.script_too_long), Modifier.padding(bottom = 10.dp))
    }
    itemsIndexed(lines, key = { index, _ -> "line$index" }) { index, line -> CodeLine(index + 1, line, lines.size) }
    if (script.foreign) item(key = "remove") {
      Section(modifier = Modifier.padding(top = PAGE_END)) {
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

/** Without "With", which the heading says already. */
@Composable
private fun ScriptMoment.short(): String = stringResource(profile?.label ?: R.string.script_when_phone)
