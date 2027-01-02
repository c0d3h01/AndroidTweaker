package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.LocalLocked
import com.c0d3h01.androidtweaker.ui.components.controls.justDone
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow

internal fun PickerKind.picked(f: TuningSettings): Set<String> = when (this) {
  PickerKind.HEAVY -> f.heavyApps
  PickerKind.LIGHT -> f.lightApps
  PickerKind.WHITELIST -> f.dozeWhitelist
  PickerKind.BLOAT -> f.bloat
}

internal fun TuneUiState.canUse(feature: TuningFeature) = feature.available(mode) && !engine.busy

/** Runs one engine command. Stays tappable without a shell: the refusal then offers to connect. */
@Composable
internal fun CommandRow(title: String, command: EngineCommand, state: TuneUiState, model: TuneActions, description: String? = null, enabled: Boolean = true) =
  ActionRow(title, running = state.engine.running == command, done = state.engine.justDone(command), enabled = enabled && !state.engine.busy, description = description) { model.run(command) }

@Composable
internal fun AppsRow(kind: PickerKind, features: TuningSettings, description: String?, enabled: Boolean, onPick: (PickerKind) -> Unit) {
  NavRow(stringResource(kind.title), description = description, value = if (LocalLocked.current) null else pluralApps(kind.picked(features).size), enabled = enabled) { onPick(kind) }
}

@Composable
internal fun pluralApps(count: Int) = pluralStringResource(R.plurals.apps_count, count, count)
