package com.c0d3h01.androidtweaker.feature.scripts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.scripts.ScriptOrigin
import com.c0d3h01.androidtweaker.core.scripts.Tool
import com.c0d3h01.androidtweaker.core.scripts.TweakScript
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.scripts.ScriptMoment
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.WordField
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionCell
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.LocalStage
import com.c0d3h01.androidtweaker.ui.components.sheets.Message
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label

val ScriptsShape = BloomShape(122.5f, 0.6f, 0.6f, 0.2f)

@Composable
fun ScriptsScreen(onBack: () -> Unit, onOpen: (Route) -> Unit, model: ScriptsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  // Few file managers know the type of a script, so any file can be picked.
  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) model.import(it) }
  ScriptEvents(model, onOpen)
  ScriptsContent(state, model, { picker.launch(arrayOf("*/*")) }, onBack, onOpen)
}

@Composable
internal fun ScriptEvents(model: ScriptsViewModel, onOpen: (Route) -> Unit) {
  val stage = LocalStage.current
  val resources = LocalResources.current
  LaunchedEffect(model) {
    model.events.collect { event ->
      when (event) {
        is ScriptEvent.Open -> onOpen(Route.Script(event.id, event.edit))
        is ScriptEvent.Say -> stage.say(Message(resources.getString(event.text, event.name), event.good))
      }
    }
  }
}

/** Every script, those of the user first. */
@Composable
internal fun ScriptsContent(state: ScriptsUiState, model: ScriptsActions, onImport: () -> Unit, onBack: () -> Unit, onOpen: (Route) -> Unit) {
  var writing by rememberSaveable { mutableStateOf(false) }
  var tool by remember { mutableStateOf<Tool?>(null) }
  Page(
    stringResource(R.string.scripts_title), onBack = onBack,
    actions = {
      RoundButton(Icons.Down, stringResource(R.string.scripts_import), onClick = onImport)
      RoundButton(Icons.Plus, stringResource(R.string.scripts_new)) { writing = true }
    },
  ) {
    if (state.settings.startPending) item(key = "paused") {
      Note(stringResource(R.string.scripts_paused), stringResource(R.string.scripts_paused_body), action = stringResource(R.string.scripts_paused_resume), onAction = model::resumeStart)
    }
    val shelf = state.shelf
    if (shelf == null) {
      item(key = "loading") { Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner(size = 36.dp) } }
      return@Page
    }
    val groups = shelf.scripts.groupBy { it.origin }
    item(key = "own") {
      Section(stringResource(R.string.scripts_own)) {
        val own = groups[ScriptOrigin.OWN].orEmpty()
        own.forEach { ScriptRow(it, state, onOpen) }
        if (own.isEmpty()) Foot(stringResource(R.string.scripts_own_none), Modifier)
      }
    }
    if (shelf.tools.isNotEmpty()) item(key = "tools") {
      Section(stringResource(R.string.scripts_tools), foot = stringResource(R.string.scripts_tools_foot)) {
        shelf.tools.forEach { NavRow(it.name, value = formatBytes(it.bytes)) { tool = it } }
      }
    }
    item(key = "mode") { BuiltIn(R.string.scripts_mode, R.string.scripts_mode_foot, groups[ScriptOrigin.MODE].orEmpty(), state, onOpen) }
    item(key = "clean") { BuiltIn(R.string.scripts_clean, null, groups[ScriptOrigin.CLEAN].orEmpty(), state, onOpen) }
  }
  if (writing) NewScriptSheet({ writing = false }, model::create)
  tool?.let { ToolSheet(it, { tool = null }, model) }
}

/** The scripts that came with the app, by name. What they do stands on their own page. */
@Composable
private fun BuiltIn(title: Int, foot: Int?, scripts: List<TweakScript>, state: ScriptsUiState, onOpen: (Route) -> Unit) = Section(stringResource(title), foot = foot?.let { stringResource(it) }) {
  CellGrid(scripts) { script, modifier ->
    val running = state.run?.takeIf { it.id == script.id }?.running == true
    val runs = ScriptMoment.entries.filter { state.settings.runs(script.id, it) }.map { it.name() }
    ActionCell(
      script.name, modifier, plain = true,
      note = if (running) stringResource(R.string.scripts_running) else if (script.edited) stringResource(R.string.scripts_edited) else runs.joinToString(", ").ifEmpty { null },
    ) { onOpen(Route.Script(script.id)) }
  }
}

@Composable
private fun ScriptRow(script: TweakScript, state: ScriptsUiState, onOpen: (Route) -> Unit) {
  val runs = ScriptMoment.entries.filter { state.settings.runs(script.id, it) }
  val running = state.run?.takeIf { it.id == script.id }?.running == true
  NavRow(
    script.name, description = if (runs.isEmpty()) script.about else runs.map { it.name() }.joinToString(", "), colored = runs.isNotEmpty(),
    value = if (running) stringResource(R.string.scripts_running) else if (script.edited) stringResource(R.string.scripts_edited) else null, accent = true,
  ) { onOpen(Route.Script(script.id)) }
}

@Composable
internal fun ScriptMoment.name(): String =
  profile?.let { stringResource(R.string.script_when_mode, stringResource(it.label)) } ?: stringResource(R.string.script_when_start)

@Composable
private fun NewScriptSheet(onDismiss: () -> Unit, onCreate: (name: String, about: String) -> Unit) {
  var name by rememberSaveable { mutableStateOf("") }
  var about by rememberSaveable { mutableStateOf("") }
  Sheet(
    stringResource(R.string.script_new_title), onDismiss,
    foot = { PetalButton(stringResource(R.string.script_new_create), enabled = name.isNotBlank()) { close { onCreate(name, about) } } },
  ) {
    WordField(name, stringResource(R.string.script_new_name)) { name = it.take(60) }
    WordField(about, stringResource(R.string.script_new_about)) { about = it.take(200) }
  }
}

@Composable
private fun ToolSheet(tool: Tool, onDismiss: () -> Unit, model: ScriptsActions) = Sheet(
  tool.name, onDismiss,
  foot = {
    PetalButton(stringResource(R.string.tool_make_script)) { close { model.scriptFor(tool.name) } }
    PetalButton(stringResource(R.string.tool_remove), weight = Weight.DANGER) { close { model.deleteTool(tool.name) } }
  },
) { Lead(stringResource(R.string.tool_body, tool.name, formatBytes(tool.bytes))) }
