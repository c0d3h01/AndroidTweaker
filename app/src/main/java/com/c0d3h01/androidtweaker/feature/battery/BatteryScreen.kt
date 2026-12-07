package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.chargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.DialGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SegmentedControl
import com.c0d3h01.androidtweaker.ui.components.StatTile
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.TileGrid
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout

private enum class BatteryTab(val label: Int) { LIVE(R.string.battery_tab_live), HEALTH(R.string.battery_tab_health), USAGE(R.string.battery_tab_usage), HISTORY(R.string.battery_tab_history) }

@Composable
fun BatteryScreen(onOpenAlerts: () -> Unit, showUsage: Boolean = false, model: BatteryViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  BatteryContent(state, onOpenAlerts, model, showUsage)
}

@Composable
fun BatteryContent(state: BatteryUiState, onOpenAlerts: () -> Unit, model: BatteryActions, showUsage: Boolean = false) {
  val askNotifications = com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission()
  var tab by rememberSaveable(showUsage) { mutableStateOf(if (showUsage) BatteryTab.USAGE else BatteryTab.LIVE) }
  var menu by remember { mutableStateOf(false) }
  val exportTitle = stringResource(R.string.battery_export)
  // Also on resume, so granting Usage access in system settings shows results right away.
  LifecycleResumeEffect(tab) {
    if (tab == BatteryTab.USAGE) model.refreshUsage()
    onPauseOrDispose {}
  }

  ScreenScaffold(
    title = stringResource(R.string.nav_battery),
    actions = {
      IconButton(onClick = onOpenAlerts) { Icon(Icons.Outlined.NotificationsActive, stringResource(R.string.battery_alerts)) }
      Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.battery_more)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
          DropdownMenuItem(text = { Text(stringResource(R.string.battery_export_csv)) }, onClick = { menu = false; model.exportCsv(exportTitle) })
          DropdownMenuItem(text = { Text(stringResource(R.string.battery_export_backup)) }, onClick = { menu = false; model.exportBackup(exportTitle) })
        }
      }
    },
  ) {
    item(key = "hero") { BatteryHero(state) }
    item(key = "tiles") { LiveTiles(state.reading) }
    item(key = "monitor") {
      RowGroup {
        SwitchRow(
          title = stringResource(R.string.battery_monitor),
          description = stringResource(
            when {
              !state.settings.monitorEnabled -> R.string.battery_monitor_off
              state.monitor == MonitorStatus.RUNNING -> R.string.battery_monitor_running
              state.monitor == MonitorStatus.STARTING -> R.string.monitor_chip_starting
              else -> R.string.battery_monitor_unavailable
            },
          ),
          checked = state.settings.monitorEnabled,
          onChange = { on ->
            if (on) askNotifications()
            model.setMonitoring(on)
          },
          icon = Icons.Rounded.ElectricMeter,
        )
      }
    }
    item(key = "tabs") {
      SegmentedControl(
        options = BatteryTab.entries.map { stringResource(it.label) },
        selected = tab.ordinal,
        onSelect = { tab = BatteryTab.entries[it] },
        modifier = Modifier.padding(top = 8.dp),
      )
    }
    item(key = "panel") {
      AnimatedContent(
        targetState = tab,
        transitionSpec = {
          val forward = targetState.ordinal > initialState.ordinal
          (slideInHorizontally(Motion.offset) { w -> if (forward) w / 3 else -w / 3 } + fadeIn(Motion.effects()))
            .togetherWith(slideOutHorizontally(Motion.offset) { w -> if (forward) -w / 3 else w / 3 } + fadeOut(Motion.effects()))
        },
        label = "batteryTab",
      ) { current ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          when (current) {
            BatteryTab.LIVE -> LivePanel(state)
            BatteryTab.HEALTH -> HealthPanel(state)
            BatteryTab.USAGE -> UsagePanel(state, onGrant = model::openUsageAccess)
            BatteryTab.HISTORY -> HistoryPanel(state, onDelete = model::deleteHistory)
          }
        }
      }
    }
  }
}

@Composable
internal fun levelColor(reading: BatteryReading?): Color {
  val signals = LocalSignals.current
  val level = reading?.level ?: return MaterialTheme.colorScheme.outline
  return when {
    reading.isCharging -> signals.charge
    level <= 15 -> signals.bad
    level <= 30 -> signals.warn
    else -> signals.good
  }
}

@Composable
private fun BatteryHero(state: BatteryUiState) {
  val reading = state.reading
  AppCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
      val dial = minOf(maxWidth * 0.72f, 260.dp)
      DialGauge(
        fraction = reading?.level?.div(100f),
        color = levelColor(reading),
        live = reading?.isCharging == true,
        size = dial,
        modifier = Modifier.semantics(mergeDescendants = true) {},
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Row(verticalAlignment = Alignment.Bottom) {
            RollingText(reading?.level?.toString() ?: "--", Readout.hero)
            Text("%", style = Readout.large, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 10.dp))
          }
          if (reading != null) {
            StatusPill(
              stringResource(reading.statusLabel),
              levelColor(reading),
              dot = reading.isCharging,
            )
          }
        }
      }
    }
    VSpace(8.dp)
    val estimate = when {
      reading == null -> null
      reading.isCharging -> state.toFullMs?.let { stringResource(R.string.time_to_full, formatDuration(it)) } ?: stringResource(R.string.measuring_charge)
      reading.isPlugged -> stringResource(R.string.plugged_not_charging)
      else -> state.remainingMs?.let { stringResource(R.string.time_left, formatDuration(it)) } ?: stringResource(R.string.measuring_drain)
    }
    if (estimate != null) {
      Text(estimate, style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
    if (reading?.isPlugged == true) {
      Caption(
        "${stringResource(reading.plugged.label)} · ${stringResource(chargeSpeed(reading.currentMa, reading.powerW, reading.plugged).label)}",
        Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }
}

@Composable
private fun LiveTiles(reading: BatteryReading?) {
  val signals = LocalSignals.current
  val hot = (reading?.tempC ?: 0f) >= 42f
  TileGrid(
    listOf(
      { m -> StatTile(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW), Icons.Rounded.Bolt, m) },
      { m -> StatTile(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), Icons.Rounded.Thermostat, m, tint = if (hot) signals.bad else MaterialTheme.colorScheme.primary) },
      { m -> StatTile(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa), Icons.Rounded.Speed, m) },
      { m -> StatTile(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv), Icons.Rounded.ElectricMeter, m) },
    ),
  )
}
