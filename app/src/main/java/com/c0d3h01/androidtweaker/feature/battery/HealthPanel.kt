package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile

@Composable
internal fun HealthPanel(state: BatteryUiState) {
  val health = state.health
  val percent = health?.percent?.coerceIn(0, 100)
  Flower(percent ?: 0, LocalProfile.current)
  Sentence(gap = 6.dp) { words(if (percent == null) stringResource(R.string.battery_seeds_unknown) else stringResource(R.string.battery_seeds_good, percent)) }
  val design = health?.designMah
  if (percent != null && design != null) {
    Foot(stringResource(R.string.battery_seeds_note, formatMah(Math.round(design / 100f)), 100 - percent, stringResource(health.grade.label)), Modifier.padding(bottom = 26.dp))
  }
  Section {
    InfoRow(stringResource(R.string.battery_capacity_now), formatMah(health?.capacityMah))
    InfoRow(stringResource(R.string.battery_capacity_design), formatMah(health?.designMah))
    InfoRow(stringResource(R.string.battery_cycles), health?.cycles?.toString() ?: "—")
  }
  val charges = state.sessions.filter { it.charging && it.quality > 0 }.takeLast(10)
  if (charges.isNotEmpty()) {
    Section(stringResource(R.string.battery_charge_quality), foot = stringResource(R.string.battery_quality_note)) {
      Pad {
        charges.reversed().forEach { s ->
          MeterRow(
            stringResource(R.string.battery_level_range, s.startLevel, s.endLevel), s.quality / 100f, "${s.quality}",
            color = if (s.quality < 80) LocalPaint.current.heart else LocalPaint.current.mode.fill, labelWidth = 92.dp,
          )
        }
      }
    }
  }
}
