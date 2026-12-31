package com.c0d3h01.androidtweaker.feature.battery

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.analysis.qualityTier
import com.c0d3h01.androidtweaker.domain.battery.chargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.AreaChart
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChartPoint
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.LevelReadout
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.Reveal
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SegmentBar
import com.c0d3h01.androidtweaker.ui.components.Stat
import com.c0d3h01.androidtweaker.ui.components.StatGroup
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.TickBar
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout
import java.util.Locale

private fun rate(value: Float?, rough: Boolean) = value?.let { String.format(Locale.US, "%s%.1f%%/h", if (rough) "≈" else "", it) } ?: "—"

@Composable
internal fun LivePanel(state: BatteryUiState, onMonitor: (Boolean) -> Unit) {
  val context = LocalContext.current
  val reading = state.reading
  // Keep nearby samples distinct on the float chart axis.
  val start = state.samples.firstOrNull()?.at ?: 0L
  fun clock(x: Float) = TimeText.clock(context, start + x.toLong())
  AppCard {
    LevelReadout(reading?.level, liveStatus(reading), liveEstimate(state))
    VSpace(12.dp)
    if (state.samples.size < 2) {
      TickBar(reading?.level?.let { it / 100f }, color = levelColor(reading?.level))
    } else {
      AreaChart(
        points = state.samples.map { ChartPoint((it.at - start).toFloat(), it.level.toFloat()) },
        color = MaterialTheme.colorScheme.primary, height = 120.dp, minY = 0f, maxY = 100f,
        label = { "${it.y.toInt()}%, ${clock(it.x)}" },
      )
      ChartEnds(clock(0f))
    }
  }
  if (state.samples.size < 2) Caption(stringResource(R.string.battery_chart_empty_body))
  StatGroup(
    listOf(
      Stat(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW)),
      Stat(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa)),
      Stat(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), LocalSignals.current.bad.takeIf { (reading?.tempC ?: 0f) >= 42f }),
      Stat(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv)),
      Stat(stringResource(R.string.battery_drain_screen_on), rate(state.drainOn, state.drainOnRough)),
      Stat(stringResource(R.string.battery_drain_screen_off), rate(state.drainOff, state.drainOffRough)),
    ),
    columns = 2,
  )
  if (state.drainOnRough || state.drainOffRough) Caption(stringResource(R.string.battery_drain_rough))
  RowGroup {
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
  val temps = state.samples.mapNotNull { s -> s.tempC?.let { ChartPoint((s.at - start).toFloat(), it) } }
  if (temps.size >= 2) {
    SectionHeader(stringResource(R.string.battery_temperature))
    AppCard {
      AreaChart(points = temps, color = LocalSignals.current.warn, height = 100.dp, label = { "${formatTemp(it.y)}, ${clock(it.x)}" })
      ChartEnds(clock(0f))
    }
  }
}

/** Such as "Charging, AC charger, fast". */
@Composable
private fun liveStatus(reading: BatteryReading?): String {
  if (reading == null) return stringResource(R.string.status_reading)
  return listOfNotNull(
    stringResource(reading.statusLabel),
    if (reading.isPlugged) stringResource(reading.plugged.label) else null,
    if (reading.isCharging) stringResource(chargeSpeed(reading.currentMa, reading.powerW, reading.plugged).label).lowercase() else null,
  ).joinToString(", ")
}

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
private fun ChartEnds(start: String) = Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
  Text(start, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  Text(stringResource(R.string.auto_status_title), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun HealthPanel(state: BatteryUiState) {
  val health = state.health
  val percent = health?.percent
  val color = when {
    percent == null -> MaterialTheme.colorScheme.outline
    percent >= 80 -> MaterialTheme.colorScheme.primary
    percent >= 65 -> LocalSignals.current.warn
    else -> LocalSignals.current.bad
  }
  AppCard {
    LevelReadout(percent, health?.let { stringResource(it.confidence.label) }.orEmpty(), health?.let { stringResource(it.grade.label) })
    VSpace(12.dp)
    TickBar(percent?.let { it / 100f }, color = color)
    VSpace(12.dp)
    InfoRow(stringResource(R.string.battery_capacity_now), formatMah(health?.capacityMah))
    InfoRow(stringResource(R.string.battery_capacity_design), formatMah(health?.designMah))
    InfoRow(stringResource(R.string.battery_cycles), health?.cycles?.toString() ?: "—")
    InfoRow(stringResource(R.string.battery_sessions_used), health?.sessionsUsed?.toString() ?: "0")
    state.reading?.health?.let { InfoRow(stringResource(R.string.battery_kernel_health), it) }
  }
  Caption(stringResource(R.string.battery_health_note))
  val charges = state.sessions.filter { it.charging && it.quality > 0 }.takeLast(10)
  if (charges.isNotEmpty()) {
    val avg = charges.map { it.quality }.average().toInt()
    SectionHeader(stringResource(R.string.battery_charge_quality)) {
      StatusPill("$avg / 100, ${stringResource(qualityTier(avg).label).lowercase()}", qualityColor(avg))
    }
    AppCard {
      charges.reversed().forEach { s ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(stringResource(R.string.battery_level_range, s.startLevel, s.endLevel), style = Readout.small, modifier = Modifier.widthIn(min = 92.dp))
          LinearMeter(s.quality / 100f, qualityColor(s.quality), Modifier.weight(1f))
          Text("${s.quality}", style = Readout.small, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 38.dp))
        }
      }
    }
    Caption(stringResource(R.string.battery_quality_note))
  }
}

@Composable
private fun qualityColor(score: Int): Color {
  val s = LocalSignals.current
  return when {
    score >= 80 -> MaterialTheme.colorScheme.primary
    score >= 55 -> s.warn
    else -> s.bad
  }
}

@Composable
internal fun UsagePanel(state: BatteryUiState, onGrant: () -> Unit, onAppInfo: () -> Unit) {
  val screen = state.screen
  val c = MaterialTheme.colorScheme
  SectionHeader(stringResource(R.string.battery_screen_week))
  if (screen == null || screen.screenOnMs + screen.screenOffMs == 0L) {
    Caption(stringResource(R.string.battery_screen_empty))
  } else {
    AppCard {
      SegmentBar(
        listOf(
          screen.screenOnMs.toFloat() to c.primary,
          screen.awakeMs.toFloat() to c.tertiary,
          screen.deepSleepMs.toFloat() to c.secondary,
        ),
      )
      VSpace(12.dp)
      Legend(c.primary, stringResource(R.string.battery_screen_on), formatDuration(screen.screenOnMs))
      Legend(c.tertiary, stringResource(R.string.battery_awake), formatDuration(screen.awakeMs))
      Legend(c.secondary, stringResource(R.string.battery_deep_sleep), formatDuration(screen.deepSleepMs))
    }
  }
  SectionHeader(stringResource(R.string.battery_apps_since_charge))
  when {
    !state.usageAccess -> RowGroup {
      NavRow(
        stringResource(R.string.battery_usage_access), description = stringResource(R.string.battery_usage_access_body),
        value = stringResource(R.string.action_grant), accent = true, onClick = onGrant,
      )
      // Since Android 13, sensitive settings can be locked for apps installed from a file.
      if (Build.VERSION.SDK_INT >= 33) {
        RowDivider()
        NavRow(stringResource(R.string.battery_usage_restricted), description = stringResource(R.string.battery_usage_restricted_body), onClick = onAppInfo)
      }
    }
    state.apps.isEmpty() -> Caption(stringResource(R.string.battery_apps_empty))
    else -> AppCard {
      state.apps.forEach { app ->
        Column(Modifier.padding(vertical = 6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(app.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
            Text(formatDuration(app.screenMs), style = Readout.small)
          }
          VSpace(4.dp)
          LinearMeter(app.share, c.primary)
        }
      }
    }
  }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
  Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
    androidx.compose.foundation.Canvas(Modifier.size(10.dp)) { drawCircle(color) }
    Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 10.dp))
    Text(value, style = Readout.small)
  }
}

@Composable
internal fun HistoryPanel(state: BatteryUiState, onDelete: () -> Unit) {
  var confirm by remember { mutableStateOf(false) }
  if (state.sessions.isEmpty()) {
    Caption(stringResource(R.string.battery_history_empty_body))
  } else {
    RowGroup {
      state.sessions.takeLast(40).reversed().forEachIndexed { i, session ->
        if (i > 0) RowDivider()
        // Without the key, the open row would change when a new session arrives.
        key(session.start) { SessionRow(session) }
      }
    }
    RowGroup { ActionRow(stringResource(R.string.battery_delete_history), running = false) { confirm = true } }
  }
  if (confirm) {
    AlertDialog(
      onDismissRequest = { confirm = false },
      icon = { Icon(Icons.Outlined.DeleteSweep, null) },
      title = { Text(stringResource(R.string.battery_delete_history)) },
      text = { Text(stringResource(R.string.battery_delete_history_body)) },
      confirmButton = { TextButton(onClick = { confirm = false; onDelete() }) { Text(stringResource(R.string.action_clear)) } },
      dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
  }
}

@Composable
private fun SessionRow(s: BatterySession) {
  val context = LocalContext.current
  var open by rememberSaveable { mutableStateOf(false) }
  Column {
    val delta = s.levelDelta
    NavRow(
      stringResource(if (s.charging) R.string.battery_session_charge else R.string.battery_session_discharge, s.startLevel, s.endLevel),
      description = "${TimeText.dateClock(context, s.start)}, ${formatDuration(s.durationMs)}",
      value = if (delta > 0) "+$delta%" else "$delta%", accent = delta > 0, open = open,
    ) { open = !open }
    Reveal(open) {
      Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        if (s.charging) {
          InfoRow(stringResource(R.string.battery_added), formatMah(s.addedMah))
          InfoRow(stringResource(R.string.battery_peak_power), formatPower(s.peakPowerW))
          InfoRow(stringResource(R.string.battery_charger), stringResource(s.charger.label))
          if (s.quality > 0) InfoRow(stringResource(R.string.battery_charge_quality), "${s.quality}, ${stringResource(qualityTier(s.quality).label).lowercase()}")
        } else {
          InfoRow(stringResource(R.string.battery_screen_on), formatDuration(s.screenOnMs))
          InfoRow(stringResource(R.string.battery_screen_off), formatDuration(s.screenOffMs))
          InfoRow(stringResource(R.string.battery_deep_sleep), formatDuration(s.deepSleepMs))
        }
        InfoRow(stringResource(R.string.battery_peak_temp), formatTemp(s.peakTempC))
      }
    }
  }
}

