package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
internal fun Standby(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.POWER)
  Section(stringResource(R.string.say_screen_off)) {
    Locked(Need.SHELL.unmet(state.mode)) {
      Sentence(gap = 0.dp) {
        switch(stringResource(R.string.say_doze), f.forceDoze, enabled = enabled) { v -> model.updateFeatures { it.copy(forceDoze = v) } }
        switch(stringResource(R.string.say_saver), f.autoPowerSave, enabled = enabled) { v -> model.updateFeatures { it.copy(autoPowerSave = v) } }
        switch(stringResource(R.string.say_kill), f.killBackground, enabled = enabled) { v -> model.updateFeatures { it.copy(killBackground = v) } }
        switch(stringResource(R.string.say_data), f.autoDataSaver, enabled = enabled) { v -> model.updateFeatures { it.copy(autoDataSaver = v) } }
      }
    }
  }
  Locked(Need.SHELL.unmet(state.mode)) {
    Sentence(gap = 0.dp) {
      words(stringResource(R.string.say_always_keep))
      petal(pluralApps(f.dozeWhitelist.size), enabled = enabled) { onPick(PickerKind.WHITELIST) }
      words(stringResource(R.string.say_awake))
    }
  }
  Foot(stringResource(R.string.standby_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
internal fun Display(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.DISPLAY)
  val need = Need.SHELL.unmet(state.mode)
  Section(stringResource(R.string.app_rule_refresh)) {
    Locked(need) {
      Chips(
        stringResource(R.string.app_rule_refresh), TuningSettings.FPS_OPTIONS, f.peakFps, { if (it == 0) stringResource(R.string.display_normal) else stringResource(R.string.app_rule_hz, it) },
        { v -> model.updateFeatures { it.copy(peakFps = v) } }, enabled = enabled,
      )
    }
  }
  Section(stringResource(R.string.display_resolution)) {
    Locked(need) {
      Chips(
        stringResource(R.string.display_resolution), Resolution.entries, f.resolutionPreset, { stringResource(it.label) },
        { v -> model.updateFeatures { it.copy(resolution = v.key) } }, enabled = enabled,
      )
    }
  }
  Section(foot = stringResource(R.string.display_foot)) {
    Locked(need) {
      SwitchRow(stringResource(R.string.say_double_tap), f.doubleTapWake, { v -> model.updateFeatures { it.copy(doubleTapWake = v) } }, description = stringResource(R.string.display_double_tap_desc), enabled = enabled)
    }
  }
}

@Composable
internal fun Network(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.NETWORK)
  Section(foot = stringResource(R.string.network_foot)) {
    Locked(Need.SHELL.unmet(state.mode)) {
      SwitchRow(stringResource(R.string.say_wifi), f.wifiSleep, { v -> model.updateFeatures { it.copy(wifiSleep = v) } }, description = stringResource(R.string.network_wifi_desc), enabled = enabled)
      SwitchRow(stringResource(R.string.network_scan), f.scanAlways, { v -> model.updateFeatures { it.copy(scanAlways = v) } }, description = stringResource(R.string.network_scan_desc), enabled = enabled)
    }
  }
}
