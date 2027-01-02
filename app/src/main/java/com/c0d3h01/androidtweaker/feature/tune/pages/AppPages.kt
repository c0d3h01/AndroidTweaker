package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.engine.AppMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.ModeState
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.justDone
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

@Composable
internal fun AppModes(state: TuneUiState, apps: List<InstalledApp>?, model: TuneActions, onPick: (PickerKind) -> Unit, onRules: () -> Unit) {
  val missing = FeatureCategory.APP_MODES.missing(state.features)
  val enabled = state.canUse(TuningFeature.PACKAGES) && missing == null
  val chosen = state.features.heavyApps + state.features.lightApps
  LaunchedEffect(chosen.isEmpty()) { if (chosen.isNotEmpty()) model.loadApps() }
  // Again once the chosen apps are read, and after every change that reached the phone.
  LaunchedEffect(chosen.isEmpty(), state.mode, state.engine.pushes, state.engine.lastResult) { if (chosen.isNotEmpty()) model.loadAppModes() }
  val need = Need.SHELL.unmet(state.mode)
  Section(foot = missing?.let { stringResource(it) }) {
    Locked(need) {
      AppsRow(PickerKind.HEAVY, state.features, stringResource(R.string.feat_heavy_desc), enabled, onPick)
      AppsRow(PickerKind.LIGHT, state.features, stringResource(R.string.feat_light_desc), enabled, onPick)
    }
  }
  if (chosen.isNotEmpty() && need == null) {
    Section(stringResource(R.string.app_modes_now), foot = if (state.appModes.values.any { it.canLower }) stringResource(R.string.app_modes_lower_foot) else null) {
      val names = remember(apps) { apps.orEmpty().associate { it.packageName to it.label } }
      chosen.sortedBy { names[it] ?: it }.forEach { name -> ModeRows(name, names[name] ?: name, state, model, enabled) }
    }
  }
  Section {
    Locked(Need.ROOT.unmet(state.mode), says = true) {
      NavRow(stringResource(R.string.app_modes_rules), description = stringResource(R.string.app_modes_rules_desc), enabled = state.mode.isRoot, onClick = onRules)
    }
  }
  Locked(need, Modifier.padding(bottom = PAGE_END)) {
    val done = state.engine.justDone(EngineCommand.Apps)
    PetalButton(
      stringResource(R.string.feat_apps_apply), enabled = !state.engine.busy, busy = state.engine.running == EngineCommand.Apps, icon = Icons.Check.takeIf { done },
    ) { model.run(EngineCommand.Apps) }
  }
}

/** One app, what it got, and a lower resolution when the game has no performance mode. */
@Composable
private fun ModeRows(name: String, label: String, state: TuneUiState, model: TuneActions, enabled: Boolean) {
  val mode = state.appModes[name]
  val scaled = name in state.features.scaledApps
  val lower = stringResource(R.string.app_modes_lower)
  AppFrame(
    name, label, model::icon,
    {
      // Every game has this switch, so a screen reader also says whose it is.
      if (scaled || mode?.canLower == true) Sentence(Modifier.semantics { contentDescription = "$label, $lower" }, gap = 0.dp, small = true) {
        switch(lower, scaled, enabled = enabled) { on -> model.updateFeatures { it.copy(scaledApps = if (on) it.scaledApps + name else it.scaledApps - name) } }
      }
    },
  ) {
    Text(label, style = Type.row, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (mode != null) Text(mode.says(name in state.features.lightApps), style = Type.second, color = LocalPaint.current.ink2)
  }
}

@Composable
private fun AppMode.says(light: Boolean): String = when (state) {
  ModeState.ON -> stringResource(if (light) R.string.app_mode_battery else R.string.app_mode_performance)
  ModeState.LOWERED -> stringResource(R.string.app_mode_lowered)
  ModeState.NOT_LOWERED -> stringResource(R.string.app_mode_not_lowered)
  ModeState.UNSUPPORTED -> stringResource(if (light) R.string.app_mode_no_battery else R.string.app_mode_no_performance)
  ModeState.NOT_A_GAME -> stringResource(R.string.app_mode_no_game)
  ModeState.NOT_INSTALLED -> stringResource(R.string.app_mode_missing)
  ModeState.OFF -> stringResource(R.string.app_mode_off)
  ModeState.UNKNOWN -> answer
}

@Composable
internal fun RemoveApps(state: TuneUiState, apps: List<InstalledApp>?, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val bloat = state.features.bloat
  val enabled = state.canUse(TuningFeature.PACKAGES)
  var confirm by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { if (bloat.isNotEmpty()) model.loadApps() }
  val need = Need.SHELL.unmet(state.mode)
  Section(foot = stringResource(R.string.feat_bloat_note)) {
    Locked(need) { NavRow(stringResource(R.string.feat_bloat_pick), value = if (need == null) pluralApps(bloat.size) else null, enabled = enabled) { onPick(PickerKind.BLOAT) } }
  }
  if (bloat.isNotEmpty() && need == null) {
    Section(stringResource(R.string.feat_selected)) {
      val names = remember(apps) { apps.orEmpty().associate { it.packageName to it.label } }
      bloat.sorted().forEach { name ->
        AppRow(name, names[name] ?: name, model::icon, name.takeIf { names[name] != null }) {
          RoundButton(Icons.Undo, stringResource(R.string.feat_restore_pkg, names[name] ?: name), enabled = enabled) { model.run(EngineCommand.Restore(name)) }
        }
      }
    }
    PetalButton(stringResource(R.string.feat_bloat_remove, pluralApps(bloat.size)), Modifier.padding(bottom = PAGE_END), Weight.DANGER, enabled = enabled) { confirm = true }
  }
  if (confirm) Ask(stringResource(R.string.feat_bloat_confirm, pluralApps(bloat.size)), stringResource(R.string.feat_bloat_confirm_body), { confirm = false }) { close ->
    PetalButton(stringResource(R.string.feat_bloat_remove_short), weight = Weight.SOLID_DANGER) { close { model.run(EngineCommand.Bloat) } }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET) { close {} }
  }
}
