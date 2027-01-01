package com.c0d3h01.androidtweaker.feature.tune.pages

import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.engine.ArtMode
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.LowMemory
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.advanced.EngineWords
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.charts.ChartHead
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.justDone
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionCell
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
internal fun Maintenance(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val running = state.engine.running
  val root = Need.ROOT.unmet(state.mode)
  val shell = Need.SHELL.unmet(state.mode)
  var recompile by rememberSaveable { mutableStateOf(false) }
  Section {
    CellGrid(
      listOf(
        Chore(CleanTarget.RAM.label, EngineCommand.Clean(CleanTarget.RAM), root), Chore(CleanTarget.CACHE.label, EngineCommand.Clean(CleanTarget.CACHE), root),
        Chore(R.string.home_doze_now, EngineCommand.DozeNow, shell), Chore(CleanTarget.LOGS.label, EngineCommand.Clean(CleanTarget.LOGS), shell),
        Chore(CleanTarget.TRIM.label, EngineCommand.Clean(CleanTarget.TRIM), root), Chore(R.string.feat_misc, EngineCommand.Misc, shell),
      ),
    ) { chore, modifier ->
      val show = LocalShowAccess.current
      ActionCell(
        stringResource(chore.title), modifier, note = chore.need?.let { stringResource(it.label) }, plain = chore.need != null, running = running == chore.command,
        done = state.engine.justDone(chore.command), enabled = !state.engine.busy,
      ) { if (chore.need != null) show(chore.need) else model.run(chore.command) }
    }
  }
  state.engine.artProgress?.let { art ->
    var details by rememberSaveable { mutableStateOf(false) }
    val done = art.completed + art.failed
    Section {
      ChartHead(stringResource(R.string.clean_art), stringResource(R.string.art_count, done, art.total))
      DotMeter(if (art.total == 0) 0f else done.toFloat() / art.total)
      Foot(if (running is EngineCommand.CompileArt && art.packageName != null) art.packageName!! else stringResource(R.string.art_progress, art.completed, art.failed), Modifier.padding(top = 4.dp, bottom = 6.dp))
      if (running is EngineCommand.CompileArt) ActionRow(stringResource(R.string.action_cancel), danger = true, onClick = model::cancelCompile)
      val result = state.engine.lastResult
      if (running == null && state.engine.lastCommand is EngineCommand.CompileArt && result != null) {
        ActionRow(stringResource(R.string.art_details)) { details = true }
        if (details) Sheet(stringResource(R.string.clean_art), { details = false }) { EngineWords(result.output) }
      }
    }
  }
  Section {
    ActionRow(stringResource(R.string.clean_recompile), running = running is EngineCommand.CompileArt, enabled = !state.engine.busy) { recompile = true }
    CommandRow(stringResource(R.string.home_reapply_features), EngineCommand.Feature, state, model, stringResource(R.string.feat_reapply_desc))
  }
  // Android 12L brought the controls for low memory.
  val lowMemory = Build.VERSION.SDK_INT >= 32
  Section(stringResource(R.string.clean_background), foot = if (lowMemory) stringResource(R.string.feat_low_memory_note) else null) {
    Locked(shell) {
      val enabled = state.canUse(TuningFeature.MAINTENANCE)
      CellGrid(listOfNotNull(R.string.feat_low_memory.takeIf { lowMemory }, R.string.feat_phantom)) { title, modifier ->
        if (title == R.string.feat_phantom) PickCell(
          stringResource(title), TuningSettings.PHANTOM_OPTIONS, f.phantomLimit, { if (it == 0) stringResource(R.string.off) else "$it" },
          { v -> model.updateFeatures { it.copy(phantomLimit = v) } }, modifier, changed = f.phantomLimit != 0, enabled = enabled,
        ) else PickCell(
          stringResource(title), LowMemory.entries, LowMemory.fromKey(f.lowMemory), { stringResource(it.label) },
          { v -> model.updateFeatures { it.copy(lowMemory = v.key) } }, modifier, changed = LowMemory.fromKey(f.lowMemory) != LowMemory.entries.first(), enabled = enabled,
        )
      }
    }
    Locked(root, Modifier.padding(top = 4.dp)) {
      SwitchRow(
        stringResource(R.string.feat_logging), f.disableLogs, { v -> model.updateFeatures { it.copy(disableLogs = v) } },
        description = listOfNotNull(stringResource(R.string.feat_logging_desc), root?.let { stringResource(it.label) }).joinToString(". "), enabled = state.canUse(TuningFeature.LOGGING),
      )
    }
  }
  if (recompile) RecompileSheet({ recompile = false }) { mode, system -> model.run(EngineCommand.CompileArt(mode, system)) }
}

private class Chore(val title: Int, val command: EngineCommand, val need: Need?)

@Composable
private fun RecompileSheet(onDismiss: () -> Unit, onStart: (ArtMode, Boolean) -> Unit) {
  var mode by rememberSaveable { mutableStateOf(ArtMode.PROFILE_GUIDED) }
  var includeSystem by rememberSaveable { mutableStateOf(false) }
  Sheet(
    stringResource(R.string.clean_art), onDismiss,
    foot = { PetalButton(stringResource(R.string.art_start)) { close { onStart(mode, includeSystem) } } },
  ) {
    Lead(stringResource(R.string.art_description))
    PageTabs(ArtMode.entries.map { stringResource(it.label) }, mode.ordinal) { mode = ArtMode.entries[it] }
    SwitchRow(stringResource(R.string.art_system), includeSystem, { includeSystem = it })
  }
}

internal val ArtMode.label: Int
  get() = when (this) {
    ArtMode.PROFILE_GUIDED -> R.string.art_profile
    ArtMode.SPEED -> R.string.art_speed
    ArtMode.VERIFY -> R.string.art_verify
  }
