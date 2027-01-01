package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Percent
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SentenceScope
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.batteryEstimate
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint

@Composable
internal fun Charging(state: TuneUiState, model: TuneActions) {
  val charging = state.features.charging
  val need = Need.ROOT.unmet(state.mode)
  val enabled = state.canUse(TuningFeature.CHARGING)
  val reading = state.reading
  fun set(change: (ChargingSettings) -> ChargingSettings) = model.updateFeatures { it.copy(charging = change(it.charging)) }
  Hero({ BatteryFlower(reading?.level, state.selection.profile, it, charging = reading?.isCharging == true, chargeLimit = if (need != null) 0 else charging.chargeLimit.takeIf { limit -> limit != 0 } ?: 100) }) {
    Percent(
      reading?.level, batteryEstimate(reading, state.estimateMs),
      if (need != null) reading?.let { stringResource(it.statusLabel) } else if (charging.chargeLimit in 1..99) stringResource(R.string.sum_limit, charging.chargeLimit) else stringResource(R.string.sum_no_limit),
    )
    if (charging.active && need == null) {
      val paint = LocalPaint.current
      when (state.charging) {
        ChargingStatus.IDLE, ChargingStatus.HOLDING -> null
        ChargingStatus.NO_ROOT -> R.string.charging_no_root to paint.warn
        ChargingStatus.UNSUPPORTED -> R.string.charging_unsupported to paint.bad
      }?.let { (text, color) -> Pill(stringResource(text), color, Modifier.padding(top = 4.dp)) }
    }
  }
  Section(stringResource(R.string.say_stop_charging)) {
    Locked(need) {
      val limit = charging.chargeLimit.takeIf { it != 100 } ?: 0
      Chips(stringResource(R.string.say_stop_charging), limits(limit), limit, { limitText(it) }, { v -> set { it.copy(chargeLimit = v) } }, enabled = enabled)
    }
  }
  Locked(need) {
    Sentence {
      words(stringResource(R.string.say_pause_above))
      FuseWord(state, model)
    }
    Sentence {
      words(stringResource(R.string.say_plugged_in))
      switch(stringResource(R.string.say_rest), charging.chargeBypass, enabled = enabled) { v -> set { it.copy(chargeBypass = v) } }
    }
  }
  Foot(stringResource(R.string.charging_foot), Modifier.padding(bottom = PAGE_END))
  if (need != null) AlertInstead(stringResource(R.string.charging_tell, state.alerts.levelAlarm), R.string.charging_tell_desc, state, model, { it.notifyLevel }) { s, on -> s.copy(notifyLevel = on) }
}

/** An alarm that works without root, where the real thing needs it. It needs the monitor, so that goes on too. */
@Composable
internal fun AlertInstead(title: String, description: Int, state: TuneUiState, model: TuneActions, isOn: (BatterySettings) -> Boolean, set: (BatterySettings, Boolean) -> BatterySettings) {
  val askNotifications = rememberNotificationPermission()
  Section(stringResource(R.string.works_now)) {
    SwitchRow(title, state.alerts.monitorEnabled && isOn(state.alerts), { on -> if (on) askNotifications(); model.updateAlerts(on) { set(it, on) } }, description = stringResource(description))
  }
}

/** From the lowest to "100%", which is no limit. One that was set otherwise is there too. */
private fun limits(now: Int): List<Int> = (ChargingSettings.LIMIT_OPTIONS.filter { it != 100 && it != 0 } + listOfNotNull(now.takeIf { it != 0 })).distinct().sorted() + 0

private fun limitText(limit: Int) = if (limit == 0) "100%" else "$limit%"

/** The charge limit as a word, on Home. */
@Composable
internal fun SentenceScope.LimitWord(limit: Int, enabled: Boolean, onSelect: (Int) -> Unit) =
  (limit.takeIf { it != 100 } ?: 0).let { now -> pick(limits(now), now, { limitText(it) }, onSelect, enabled = enabled) }

/** On the Charging and the Heat page. */
@Composable
internal fun SentenceScope.FuseWord(state: TuneUiState, model: TuneActions) = pick(
  ChargingSettings.FUSE_OPTIONS, state.features.charging.tempFuse, { if (it == 0) stringResource(R.string.say_any_heat) else "$it °C" },
  { v -> model.updateFeatures { it.copy(charging = it.charging.copy(tempFuse = v)) } }, enabled = state.canUse(TuningFeature.CHARGING),
)
