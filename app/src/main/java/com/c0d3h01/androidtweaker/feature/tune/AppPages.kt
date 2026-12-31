package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.ui.components.Ask
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.PetalButton
import com.c0d3h01.androidtweaker.ui.components.RoundButton
import com.c0d3h01.androidtweaker.ui.components.Section
import com.c0d3h01.androidtweaker.ui.components.Weight
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
internal fun AppModes(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val enabled = state.canUse(TuningFeature.PACKAGES)
  Section {
    AppsRow(PickerKind.HEAVY, state.features, stringResource(R.string.feat_heavy_desc), enabled, onPick)
    AppsRow(PickerKind.LIGHT, state.features, stringResource(R.string.feat_light_desc), enabled, onPick)
  }
  Section { CommandRow(stringResource(R.string.feat_apps_apply), EngineCommand.Apps, state, model) }
}

@Composable
internal fun RemoveApps(state: TuneUiState, apps: List<InstalledApp>?, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val bloat = state.features.bloat
  val enabled = state.canUse(TuningFeature.PACKAGES)
  var confirm by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { if (bloat.isNotEmpty()) model.loadApps() }
  Section(foot = stringResource(R.string.feat_bloat_note)) {
    NavRow(stringResource(R.string.feat_bloat_pick), value = pluralApps(bloat.size), enabled = enabled) { onPick(PickerKind.BLOAT) }
  }
  if (bloat.isNotEmpty()) {
    Section(stringResource(R.string.feat_selected)) {
      val names = remember(apps) { apps.orEmpty().associate { it.packageName to it.label } }
      bloat.sorted().forEach { name ->
        AppRow(name, names[name] ?: name, model::icon, name.takeIf { names[name] != null }) {
          RoundButton(Icons.Undo, stringResource(R.string.feat_restore_pkg, names[name] ?: name), enabled = enabled) { model.run(EngineCommand.Restore(name)) }
        }
      }
    }
    PetalButton(stringResource(R.string.feat_bloat_remove, pluralApps(bloat.size)), Modifier.padding(bottom = 26.dp), Weight.DANGER, enabled = enabled) { confirm = true }
  }
  if (confirm) Ask(stringResource(R.string.feat_bloat_confirm, pluralApps(bloat.size)), stringResource(R.string.feat_bloat_confirm_body), { confirm = false }) { close ->
    PetalButton(stringResource(R.string.feat_bloat_remove_short), weight = Weight.SOLID_DANGER, height = 50.dp) { close { model.run(EngineCommand.Bloat) } }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
  }
}
