package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.chargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.LevelHeader
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import java.util.Locale

private const val COLUMNS = 16

private fun rate(value: Float?, rough: Boolean) = value?.let { String.format(Locale.US, "%s%.1f\u00A0%%/h", if (rough) "≈" else "", it) } ?: "—"

@Composable
internal fun LivePanel(state: BatteryUiState, onMonitor: (Boolean) -> Unit) {
  val reading = state.reading
  LevelHeader(reading?.level, liveEstimate(state) ?: stringResource(R.string.status_reading), reading?.let { liveStatus(it) }, Modifier.padding(bottom = 22.dp))
  DayCharts(state.samples)
  val rough = state.drainOnRough || state.drainOffRough
  Section(stringResource(R.string.battery_now), foot = if (rough) stringResource(R.string.battery_drain_rough) else null) {
    StatGrid(
      listOf(
        Stat(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW)),
        Stat(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa)),
        Stat(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), color = LocalPaint.current.bad.takeIf { (reading?.tempC ?: 0f) >= 42f }),
        Stat(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv)),
        Stat(stringResource(R.string.battery_drain_screen_on), rate(state.drainOn, state.drainOnRough)),
        Stat(stringResource(R.string.battery_drain_screen_off), rate(state.drainOff, state.drainOffRough)),
      ),
      columns = 2,
    )
  }
  Section(foot = if (state.samples.size < 2) stringResource(R.string.battery_chart_empty_body) else null) {
    SwitchRow(
      stringResource(R.string.battery_monitor), state.settings.monitorEnabled, onMonitor,
      description = stringResource(
        when {
          !state.settings.monitorEnabled -> R.string.battery_monitor_off
          state.monitor == MonitorStatus.RUNNING -> R.string.battery_monitor_running
          state.monitor == MonitorStatus.STARTING -> R.string.monitor_chip_starting
          else -> R.string.battery_monitor_unavailable
        },
      ),
    )
  }
}

/** The recorded level and temperature, in as many columns as a finger can tell apart. */
@Composable
private fun DayCharts(samples: List<BatterySample>) {
  if (samples.size < 2) return
  val context = LocalContext.current
  val slots = remember(samples) { slots(samples) }
  val ends = TimeText.clock(context, samples.first().at) to stringResource(R.string.auto_status_title)
  Section(stringResource(R.string.battery_day), foot = stringResource(R.string.battery_day_note)) {
    Pad {
      SeedChart(       slots.map { slot -> ChartColumn(slot?.let { it.level / 100f }, slot?.let { "${it.level}%, ${TimeText.clock(context, it.at)}" } ?: "—", bright = slot?.charging == true) },
        ends = ends,
      )
    }
  }
  val temps = slots.mapNotNull { it?.tempC }
  if (temps.size < 2) return
  // The span of a normal day, so that a tenth of a degree doesn't look like heat.
  val low = minOf(29f, temps.min())
  val high = maxOf(39f, temps.max())
  Section(stringResource(R.string.battery_temperature), foot = stringResource(R.string.battery_warmth_note)) {
    Pad {
      SeedChart(
        slots.map { slot ->
          val celsius = slot?.tempC
          ChartColumn(celsius?.let { (it - low) / (high - low) }, if (celsius == null) "—" else "${formatTemp(celsius)}, ${TimeText.clock(context, slot.at)}", bright = (celsius ?: 0f) > 36f)
        },
        rows = 1, ends = ends,
      )
    }
  }
}

/** The last sample in each of [COLUMNS] equal parts of the time. Null where the monitor was off. */
private fun slots(samples: List<BatterySample>): List<BatterySample?> {
  val start = samples.first().at
  val span = (samples.last().at - start).coerceAtLeast(1)
  val slots = arrayOfNulls<BatterySample>(COLUMNS)
  samples.forEach { slots[((it.at - start) * COLUMNS / span).toInt().coerceAtMost(COLUMNS - 1)] = it }
  return slots.asList()
}

/** Such as "Charging, AC charger, fast". */
@Composable
private fun liveStatus(reading: BatteryReading): String = listOfNotNull(
  stringResource(reading.statusLabel),
  if (reading.isPlugged) stringResource(reading.plugged.label) else null,
  if (reading.isCharging) stringResource(chargeSpeed(reading.currentMa, reading.powerW, reading.plugged).label).lowercase() else null,
).joinToString(", ")

@Composable
private fun liveEstimate(state: BatteryUiState): String? {
  val reading = state.reading ?: return null
  return when {
    reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
    reading.isCharging -> state.toFullMs?.let { stringResource(R.string.time_to_full, formatDuration(it)) } ?: stringResource(R.string.measuring_charge)
    reading.isPlugged -> stringResource(R.string.plugged_not_charging)
    else -> state.remainingMs?.let { stringResource(R.string.time_left, formatDuration(it)) } ?: stringResource(R.string.measuring_drain)
  }
}

@Composable
internal fun Flower(level: Int?, profile: Profile?, colors: ((Int) -> Color)? = null) =
  Box(Modifier.fillMaxWidth().padding(bottom = 22.dp), contentAlignment = Alignment.Center) {
    BatteryFlower(level, profile, Modifier.widthIn(max = 330.dp), colors = colors)
  }
