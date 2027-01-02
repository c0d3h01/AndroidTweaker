package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.hottest
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.feature.device.heatColor
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow

@Composable
internal fun Heat(state: TuneUiState, model: TuneActions, onOpen: (Route) -> Unit) {
  val f = state.features
  val enabled = state.canUse(TuningFeature.THERMAL)
  val need = Need.ROOT.unmet(state.mode)
  val cpu = state.thermal.hottest("CPU")
  val gpu = state.thermal.hottest("GPU")
  Section(foot = if (!state.mode.hasShell && cpu == null && gpu == null) stringResource(R.string.heat_hidden) else null) {
    StatGrid(
      listOf(R.string.nav_battery to state.reading?.tempC, R.string.group_cpu to cpu, R.string.group_gpu to gpu).map { (name, celsius) ->
        Stat(stringResource(name), formatTemp(celsius), color = heatColor(55f).takeIf { celsius != null && name == R.string.group_cpu && celsius >= 55f })
      },
    )
  }
  Locked(need) {
    Sentence {
      words(stringResource(R.string.say_battery_mode_above))
      pick(
        AutoProfileSettings.THERMAL_OPTIONS, state.auto.thermalLimit, { if (it == 0) stringResource(R.string.auto_never) else "$it °C" },
        { v -> model.updateSmart { it.copy(thermalLimit = v) } }, enabled = state.mode.isRoot && state.auto.enabled,
      )
    }
    Sentence(gap = if (state.auto.enabled || need != null) PAGE_END else 0.dp) {
      words(stringResource(R.string.say_pause_charging_above))
      FuseWord(state, model)
    }
  }
  if (!state.auto.enabled && need == null) Foot(stringResource(R.string.heat_guard_needs_smart), Modifier.padding(bottom = PAGE_END))
  if (need != null) AlertInstead(stringResource(R.string.heat_tell, state.alerts.highTempC), R.string.heat_tell_desc, state, model, { it.notifyHighTemp }) { s, on -> s.copy(notifyHighTemp = on) }
  Section(stringResource(R.string.heat_risky), action = stringResource(R.string.device_live_monitor), onAction = { onOpen(Route.Monitor) }) {
    Locked(need) {
      SwitchRow(
        stringResource(R.string.feat_throttle), f.throttleOff, { v -> model.updateFeatures { it.copy(throttleOff = v) } },
        description = stringResource(R.string.feat_throttle_desc), enabled = enabled,
      )
      SwitchRow(
        stringResource(R.string.feat_gpu_lock), f.gpuLock, { v -> model.updateFeatures { it.copy(gpuLock = v) } },
        description = stringResource(if (f.gpuLock) R.string.feat_gpu_lock_on_desc else R.string.feat_gpu_lock_desc), enabled = enabled,
      )
    }
  }
  if (f.throttleOff) Note(stringResource(R.string.warn_throttle), stringResource(R.string.warn_throttle_body))
  if (f.gpuLock) Note(stringResource(R.string.warn_gpu_lock), stringResource(R.string.warn_gpu_lock_body))
}
