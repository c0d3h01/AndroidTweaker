package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.tuning.Resolution
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
internal fun Standby(state: TuneUiState, model: TuneActions, onPick: (PickerKind) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.POWER)
  Sentence(gap = 0.dp) { words(stringResource(R.string.say_screen_off)) }
  Sentence {
    switch(stringResource(R.string.say_doze), f.forceDoze, enabled = enabled) { v -> model.updateFeatures { it.copy(forceDoze = v) } }
    switch(stringResource(R.string.say_kill), f.killBackground, enabled = enabled) { v -> model.updateFeatures { it.copy(killBackground = v) } }
    switch(stringResource(R.string.say_saver), f.autoPowerSave, enabled = enabled) { v -> model.updateFeatures { it.copy(autoPowerSave = v) } }
    switch(stringResource(R.string.say_data), f.autoDataSaver, enabled = enabled) { v -> model.updateFeatures { it.copy(autoDataSaver = v) } }
  }
  Sentence {
    words(stringResource(R.string.say_always_keep))
    petal(pluralApps(f.dozeWhitelist.size), enabled = enabled) { onPick(PickerKind.WHITELIST) }
    words(stringResource(R.string.say_awake))
  }
  Foot(stringResource(R.string.standby_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
internal fun Display(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.DISPLAY)
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_refresh))
    pick(
      TuningSettings.FPS_OPTIONS, f.peakFps, { if (it == 0) stringResource(R.string.say_normal_speed) else stringResource(R.string.app_rule_hz, it) },
      { v -> model.updateFeatures { it.copy(peakFps = v) } }, enabled = enabled,
    )
  }
  Sentence {
    words(stringResource(R.string.say_in))
    pick(Resolution.entries, f.resolutionPreset, { stringResource(it.label) }, { v -> model.updateFeatures { it.copy(resolution = v.key) } }, enabled = enabled)
    words(stringResource(R.string.say_resolution))
  }
  Sentence { switch(stringResource(R.string.say_double_tap), f.doubleTapWake, enabled = enabled) { v -> model.updateFeatures { it.copy(doubleTapWake = v) } } }
  Foot(stringResource(R.string.display_foot), Modifier.padding(bottom = PAGE_END))
}

@Composable
internal fun Network(state: TuneUiState, model: TuneActions) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.NETWORK)
  Sentence(gap = 0.dp) { switch(stringResource(R.string.say_wifi), f.wifiSleep, enabled = enabled) { v -> model.updateFeatures { it.copy(wifiSleep = v) } } }
  Sentence { words(stringResource(R.string.say_wifi_when)) }
  Sentence {
    switch(stringResource(R.string.say_scan), f.scanAlways, enabled = enabled) { v -> model.updateFeatures { it.copy(scanAlways = v) } }
    words(stringResource(R.string.say_scan_what))
  }
  Foot(stringResource(R.string.network_foot), Modifier.padding(bottom = PAGE_END))
}
