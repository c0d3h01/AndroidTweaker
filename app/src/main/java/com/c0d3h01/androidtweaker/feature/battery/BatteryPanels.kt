package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.AreaChart
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChartPoint
import com.c0d3h01.androidtweaker.ui.components.EmptyState
import com.c0d3h01.androidtweaker.ui.components.IconBadge
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RingGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SegmentBar
import com.c0d3h01.androidtweaker.ui.components.StatTile
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.TileGrid
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout
import java.util.Locale

private fun rate(value: Float?) = value?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "—"

@Composable
internal fun LivePanel(state: BatteryUiState) {
  val context = LocalContext.current
  val primary = MaterialTheme.colorScheme.primary
  val signals = LocalSignals.current
  if (state.samples.size < 2) {
    AppCard { EmptyState(Icons.Rounded.AutoGraph, stringResource(R.string.battery_chart_empty), body = stringResource(R.string.battery_chart_empty_body)) }
    return
  }
  // Keep nearby samples distinct on the float chart axis.
  val startMillis = state.samples.first().at
  AppCard {
    SectionHeader(stringResource(R.string.battery_level_24h)) {
      Text(stringResource(R.string.battery_scrub_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    VSpace(8.dp)
    AreaChart(
      points = state.samples.map { ChartPoint((it.at - startMillis).toFloat(), it.level.toFloat()) },
      color = primary,
      minY = 0f,
      maxY = 100f,
      label = { "${it.y.toInt()}% · ${TimeText.clock(context, startMillis + it.x.toLong())}" },
    )
  }
  val temps = state.samples.mapNotNull { s -> s.tempC?.let { ChartPoint((s.at - startMillis).toFloat(), it) } }
  if (temps.size >= 2) {
    AppCard {
      SectionHeader(stringResource(R.string.battery_temperature))
      VSpace(8.dp)
      AreaChart(points = temps, color = signals.warn, height = 120.dp, label = { "${formatTemp(it.y)} · ${TimeText.clock(context, startMillis + it.x.toLong())}" })
    }
  }
  TileGrid(
    listOf(
      { m -> StatTile(stringResource(R.string.battery_drain_screen_on), rate(state.drainOn), Icons.Rounded.PhoneAndroid, m, shape = Silhouette.Pill) },
      { m -> StatTile(stringResource(R.string.battery_drain_screen_off), rate(state.drainOff), Icons.Rounded.Bedtime, m, tint = MaterialTheme.colorScheme.secondary, shape = Silhouette.Arch) },
    ),
  )
}

@Composable
internal fun HealthPanel(state: BatteryUiState) {
  val health = state.health
  val signals = LocalSignals.current
  val color = when {
    health?.percent == null -> MaterialTheme.colorScheme.outline
    health.percent!! >= 80 -> signals.good
    health.percent!! >= 65 -> signals.warn
    else -> signals.bad
  }
  AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      RingGauge(health?.percent?.div(100f), color, size = 104.dp, stroke = 12.dp)
      Column(Modifier.weight(1f).padding(start = 20.dp)) {
        Text(stringResource(R.string.battery_health), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RollingText(health?.percent?.let { "$it%" } ?: "—", Readout.large)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          if (health != null) {
            StatusPill(stringResource(health.grade.label), color)
            StatusPill(stringResource(health.confidence.label), MaterialTheme.colorScheme.secondary)
          }
        }
      }
    }
    VSpace(16.dp)
    InfoRow(stringResource(R.string.battery_capacity_now), formatMah(health?.capacityMah))
    InfoRow(stringResource(R.string.battery_capacity_design), formatMah(health?.designMah))
    InfoRow(stringResource(R.string.battery_cycles), health?.cycles?.toString() ?: "—")
    InfoRow(stringResource(R.string.battery_sessions_used), health?.sessionsUsed?.toString() ?: "0")
    state.reading?.health?.let { InfoRow(stringResource(R.string.battery_kernel_health), it) }
    VSpace(8.dp)
    Caption(stringResource(R.string.battery_health_note))
  }
  val charges = state.sessions.filter { it.charging && it.quality > 0 }.takeLast(10)
  if (charges.isNotEmpty()) {
    AppCard {
      SectionHeader(stringResource(R.string.battery_charge_quality))
      val avg = charges.map { it.quality }.average().toInt()
      Row(verticalAlignment = Alignment.CenterVertically) {
        RollingText("$avg", Readout.large)
        Text(" / 100", style = Readout.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer1()
        StatusPill(stringResource(qualityTier(avg).label), qualityColor(avg))
      }
      VSpace(8.dp)
      charges.reversed().forEach { s ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
          Text("${s.startLevel}→${s.endLevel}%", style = Readout.small, modifier = Modifier.width(88.dp))
          LinearMeter(s.quality / 100f, qualityColor(s.quality), Modifier.weight(1f))
          Text("${s.quality}", style = Readout.small, modifier = Modifier.padding(start = 10.dp).width(28.dp))
        }
      }
      Caption(stringResource(R.string.battery_quality_note))
    }
  }
}

@Composable
private fun Spacer1() = androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))

@Composable
private fun qualityColor(score: Int): Color {
  val s = LocalSignals.current
  return when {
    score >= 80 -> s.good
    score >= 55 -> s.warn
    else -> s.bad
  }
}

@Composable
internal fun UsagePanel(state: BatteryUiState, onGrant: () -> Unit) {
  val screen = state.screen
  val c = MaterialTheme.colorScheme
  AppCard {
    SectionHeader(stringResource(R.string.battery_screen_week))
    if (screen == null || screen.screenOnMs + screen.screenOffMs == 0L) {
      Caption(stringResource(R.string.battery_screen_empty))
    } else {
      VSpace(8.dp)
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
  AppCard {
    SectionHeader(stringResource(R.string.battery_apps_since_charge))
    when {
      !state.usageAccess -> EmptyState(
        Icons.Rounded.QueryStats, stringResource(R.string.battery_usage_access),
        body = stringResource(R.string.battery_usage_access_body),
        action = stringResource(R.string.action_grant), onAction = onGrant,
      )
      state.apps.isEmpty() -> Caption(stringResource(R.string.battery_apps_empty))
      else -> state.apps.forEach { app ->
        Column(Modifier.padding(vertical = 6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(app.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
            Text(formatDuration(app.screenMs), style = Readout.small)
          }
          VSpace(4.dp)
          LinearMeter(app.share, c.primary, height = 6.dp)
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
    AppCard { EmptyState(Icons.Rounded.History, stringResource(R.string.battery_history_empty), body = stringResource(R.string.battery_history_empty_body)) }
  } else {
    state.sessions.takeLast(40).reversed().forEach { SessionCard(it) }
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
      Icon(Icons.Outlined.DeleteSweep, null)
      Text(stringResource(R.string.battery_delete_history), modifier = Modifier.padding(start = 8.dp))
    }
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
private fun SessionCard(s: BatterySession) {
  val context = LocalContext.current
  val signals = LocalSignals.current
  var open by remember { mutableStateOf(false) }
  AppCard(onClick = { open = !open }, container = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconBadge(
        if (s.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
        if (s.charging) signals.charge else MaterialTheme.colorScheme.secondary,
        shape = if (s.charging) Silhouette.SoftBurst else Silhouette.Pill,
      )
      Column(Modifier.weight(1f).padding(start = 14.dp)) {
        Text(
          stringResource(if (s.charging) R.string.battery_session_charge else R.string.battery_session_discharge, s.startLevel, s.endLevel),
          style = MaterialTheme.typography.titleMediumEmphasized,
        )
        Text(
          "${TimeText.dateClock(context, s.start)} · ${formatDuration(s.durationMs)}",
          style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      val delta = s.levelDelta
      Text(if (delta > 0) "+$delta%" else "$delta%", style = Readout.medium, color = if (delta >= 0) signals.good else MaterialTheme.colorScheme.onSurface)
    }
    com.c0d3h01.androidtweaker.ui.components.Reveal(open) {
      Column(Modifier.padding(top = 12.dp)) {
        if (s.charging) {
          InfoRow(stringResource(R.string.battery_added), formatMah(s.addedMah))
          InfoRow(stringResource(R.string.battery_peak_power), formatPower(s.peakPowerW))
          InfoRow(stringResource(R.string.battery_charger), stringResource(s.charger.label))
          if (s.quality > 0) InfoRow(stringResource(R.string.battery_charge_quality), "${s.quality} · ${stringResource(qualityTier(s.quality).label)}")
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

