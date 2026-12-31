package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.AccessBanner
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun FeatureScreen(category: FeatureCategory, onBack: () -> Unit, onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val live = remember(model, category) { model.live(category) }
  val state by live.collectAsStateWithLifecycle(remember(model, category) { model.state.value })
  val apps by model.apps.collectAsStateWithLifecycle()
  FeatureContent(category, state, apps, model, onBack, onOpen)
}

@Composable
fun FeatureContent(
  category: FeatureCategory,
  state: TuneUiState,
  apps: List<InstalledApp>?,
  model: TuneActions,
  onBack: () -> Unit,
  onOpen: (Route) -> Unit,
) {
  // Not saved: a restored picker would have no apps and an empty choice, which Save would store.
  var picker by remember { mutableStateOf<PickerKind?>(null) }
  var help by remember { mutableStateOf(false) }
  fun pick(kind: PickerKind) {
    picker = kind
    model.loadApps()
  }
  Page(
    // The flower of the battery stands on the first page, so it needs no other pattern.
    stringResource(category.label), onBack = onBack, glyph = category.shape.takeIf { category != FeatureCategory.CHARGING },
    actions = { RoundButton(Icons.Info, stringResource(R.string.help_page)) { help = true } },
  ) {
    if (if (category.needsRoot) !state.mode.isRoot else !state.mode.hasShell) item(key = "access") { AccessBanner(state.mode) }
    item(key = "page") {
      Column {
        when (category) {
          FeatureCategory.CHARGING -> Charging(state, model)
          FeatureCategory.HEAT -> Heat(state, model, onOpen)
          FeatureCategory.STANDBY -> Standby(state, model, ::pick)
          FeatureCategory.DISPLAY -> Display(state, model)
          FeatureCategory.NETWORK -> Network(state, model)
          FeatureCategory.APP_MODES -> AppModes(state, apps, model, ::pick) { onOpen(Route.AppRules) }
          FeatureCategory.REMOVE_APPS -> RemoveApps(state, apps, model, ::pick)
          FeatureCategory.MAINTENANCE -> Maintenance(state, model)
        }
      }
    }
  }
  if (help) HelpSheet(category.label, category.help) { help = false }
  picker?.let { kind ->
    AppPickerSheet(
      kind = kind, apps = apps, initial = kind.picked(state.features), icon = model::icon,
      onSave = { picked -> model.updateFeatures { kind.save(it, picked) } },
      onDismiss = { picker = null },
    )
  }
}

private fun PickerKind.save(f: TuningSettings, picked: Set<String>): TuningSettings = when (this) {
  PickerKind.HEAVY -> f.copy(heavyApps = picked)
  PickerKind.LIGHT -> f.copy(lightApps = picked)
  PickerKind.WHITELIST -> f.copy(dozeWhitelist = picked)
  PickerKind.BLOAT -> f.copy(bloat = picked)
}
