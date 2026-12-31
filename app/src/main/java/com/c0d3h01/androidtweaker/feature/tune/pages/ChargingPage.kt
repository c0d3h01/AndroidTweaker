package com.c0d3h01.androidtweaker.feature.tune.pages

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SentenceScope
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint

@Composable
internal fun Charging(state: TuneUiState, model: TuneActions) {
  val charging = state.features.charging
  val rooted = state.mode.isRoot
  val enabled = state.canUse(TuningFeature.CHARGING)
  fun set(change: (ChargingSettings) -> ChargingSettings) = model.updateFeatures { it.copy(charging = change(it.charging)) }

  BatteryFlower(
    state.reading?.level, state.selection.profile, Modifier.fillMaxWidth().padding(bottom = 22.dp).wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 330.dp),
    charging = state.reading?.isCharging == true, chargeLimit = charging.chargeLimit,
    onLimit = if (rooted) { limit -> set { it.copy(chargeLimit = limit) } } else null,
  )
  if (charging.active) {
    val paint = LocalPaint.current
    when (state.charging) {
      ChargingStatus.IDLE, ChargingStatus.HOLDING -> null
      ChargingStatus.NO_ROOT -> R.string.charging_no_root to paint.warn
      ChargingStatus.UNSUPPORTED -> R.string.charging_unsupported to paint.bad
    }?.let { (text, color) -> Pill(stringResource(text), color, Modifier.padding(bottom = 10.dp)) }
  }
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_stop_charging))
    LimitWord(charging.chargeLimit, enabled) { v -> set { it.copy(chargeLimit = v) } }
  }
  Sentence {
    words(stringResource(R.string.say_pause_above))
    FuseWord(state, model)
  }
  Sentence(small = true) {
    words(stringResource(R.string.say_plugged_in))
    switch(stringResource(R.string.say_rest), charging.chargeBypass, enabled = enabled) { v -> set { it.copy(chargeBypass = v) } }
  }
  Foot(stringResource(if (rooted) R.string.charging_foot else R.string.charging_foot_locked), Modifier.padding(top = 14.dp, bottom = PAGE_END))
}

/** The charge limit as a word, on Home and on the Charging page. */
@Composable
internal fun SentenceScope.LimitWord(limit: Int, enabled: Boolean, onSelect: (Int) -> Unit) =
  pick(ChargingSettings.LIMIT_OPTIONS.filter { it != 100 }, limit.takeIf { it != 100 } ?: 0, { if (it == 0) "100%" else "$it%" }, onSelect, enabled = enabled)

/** On the Charging and the Heat page. */
@Composable
internal fun SentenceScope.FuseWord(state: TuneUiState, model: TuneActions) = pick(
  ChargingSettings.FUSE_OPTIONS, state.features.charging.tempFuse, { if (it == 0) stringResource(R.string.say_any_heat) else "$it °C" },
  { v -> model.updateFeatures { it.copy(charging = it.charging.copy(tempFuse = v)) } }, enabled = state.canUse(TuningFeature.CHARGING),
)
