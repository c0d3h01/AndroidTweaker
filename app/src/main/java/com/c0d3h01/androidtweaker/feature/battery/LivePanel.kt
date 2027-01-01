package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.chargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.page.Percent
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import java.util.Locale

private fun rate(value: Float?, rough: Boolean) = value?.let { String.format(Locale.US, "%s%.1f\u00A0%%/h", if (rough) "≈" else "", it) } ?: "—"

@Composable
internal fun LivePanel(state: BatteryUiState, onMonitor: (Boolean) -> Unit) {
  val reading = state.reading
  Hero({ BatteryFlower(reading?.level, LocalProfile.current, it, charging = reading?.isCharging == true) }) {
    Percent(reading?.level, reading?.let { liveStatus(it) } ?: stringResource(R.string.status_reading), liveEstimate(state))
  }
  DayChart(state.samples, heat = true)
  val rough = state.drainOnRough || state.drainOffRough
  Section(foot = if (rough) stringResource(R.string.battery_drain_rough) else null) {
    StatGrid(
      listOf(
        Stat(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW)),
        Stat(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), color = LocalPaint.current.bad.takeIf { (reading?.tempC ?: 0f) >= 42f }),
        Stat(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa)),
        Stat(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv)),
        Stat(stringResource(R.string.battery_screen_on), rate(state.drainOn, state.drainOnRough)),
        Stat(stringResource(R.string.battery_screen_off), rate(state.drainOff, state.drainOffRough)),
      ),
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
