package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Percent
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile

@Composable
internal fun HealthPanel(state: BatteryUiState) {
  val health = state.health
  val percent = health?.percent?.coerceIn(0, 100)
  Hero({ BatteryFlower(percent ?: 0, LocalProfile.current, it) }) {
    Percent(percent, stringResource(R.string.home_battery_health), if (percent == null) stringResource(R.string.battery_seeds_unknown) else stringResource(health.grade.label))
  }
  // What the phone says about itself is known before the first charge.
  val design = health?.designMah ?: state.reading?.designMah
  Section(foot = if (percent != null && design != null) stringResource(R.string.battery_seeds_note, formatMah(Math.round(design / 100f)), 100 - percent) else null) {
    StatGrid(
      listOf(
        Stat(stringResource(R.string.battery_capacity_now), formatMah(health?.capacityMah)),
        Stat(stringResource(R.string.battery_capacity_design), formatMah(design)),
        Stat(stringResource(R.string.battery_cycles), (health?.cycles ?: state.reading?.cycles)?.toString() ?: "—"),
      ),
    )
  }
  val charges = state.sessions.filter { it.charging && it.quality > 0 }.takeLast(10)
  if (charges.isNotEmpty()) {
    Section(stringResource(R.string.battery_charge_quality), foot = stringResource(R.string.battery_quality_note)) {
      Pad {
        charges.reversed().forEach { s ->
          MeterRow(
            stringResource(R.string.battery_level_range, s.startLevel, s.endLevel), s.quality / 100f, "${s.quality}",
            color = if (s.quality < 80) LocalPaint.current.heart else LocalPaint.current.mode.fill, labelWidth = 84.dp, valueWidth = 26.dp,
          )
        }
      }
    }
  }
}
