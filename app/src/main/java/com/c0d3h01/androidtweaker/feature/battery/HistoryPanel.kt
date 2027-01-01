package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.analysis.qualityTier
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.SeedStrip
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

@Composable
internal fun HistoryPanel(state: BatteryUiState, onDelete: () -> Unit) {
  var confirm by remember { mutableStateOf(false) }
  if (state.sessions.isEmpty()) {
    EmptyState(Icons.Clock, stringResource(R.string.battery_history_empty), stringResource(R.string.battery_history_empty_body))
  } else {
    Section(foot = stringResource(R.string.battery_history_note)) {
      state.sessions.takeLast(40).reversed().forEach { session ->
        // Without the key, the open sheet would change when a new session arrives.
        key(session.start) { SessionRow(session) }
      }
    }
    Section { ActionRow(stringResource(R.string.battery_delete_history), danger = true) { confirm = true } }
  }
  if (confirm) Ask(stringResource(R.string.battery_delete_history_ask), stringResource(R.string.battery_delete_history_body), { confirm = false }) { close ->
    PetalButton(stringResource(R.string.battery_delete_history_do), weight = Weight.SOLID_DANGER) { close(onDelete) }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET) { close {} }
  }
}

@Composable
private fun SessionRow(session: BatterySession) {
  var open by rememberSaveable { mutableStateOf(false) }
  val title = stringResource(if (session.charging) R.string.battery_session_charge else R.string.battery_session_discharge, session.startLevel, session.endLevel)
  val time = "${TimeText.dayClock(LocalContext.current, session.start)}, ${formatDuration(session.durationMs)}"
  Row(
    Modifier.rowOut().fillMaxWidth().press(petal(16.dp, 5.dp)) { open = true }.heightIn(min = 46.dp).padding(horizontal = 8.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = Type.row)
      Text(time, style = Type.second, color = LocalPaint.current.ink2)
    }
    SeedStrip(session.startLevel, session.endLevel, Modifier.width(112.dp))
  }
  if (open) Sheet(title, { open = false }) {
    Lead(time)
    if (session.charging) {
      InfoRow(stringResource(R.string.battery_added), formatMah(session.addedMah))
      InfoRow(stringResource(R.string.battery_peak_power), formatPower(session.peakPowerW))
      InfoRow(stringResource(R.string.battery_charger), stringResource(session.charger.label))
      if (session.quality > 0) InfoRow(stringResource(R.string.battery_quality_score), "${session.quality}, ${stringResource(qualityTier(session.quality).label).lowercase()}")
    } else {
      InfoRow(stringResource(R.string.battery_screen_on), formatDuration(session.screenOnMs))
      InfoRow(stringResource(R.string.battery_screen_off), formatDuration(session.screenOffMs))
      InfoRow(stringResource(R.string.battery_deep_sleep), formatDuration(session.deepSleepMs))
    }
    InfoRow(stringResource(R.string.battery_peak_temp), formatTemp(session.peakTempC))
  }
}
