package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.theme.AppShape
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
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
          (slideInHorizontally(Motion.offset) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(Motion.effects()))
            .togetherWith(slideOutHorizontally(Motion.offset) { w -> if (forward) -w / 4 else w / 4 } + fadeOut(Motion.effectsFast()))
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

/**
 * The hero: a large expressive progress ring. While the phone charges the active
 * arc turns into a travelling wave, so the ring itself shows energy flowing in;
 * on battery it is a calm, flat arc.
 */
@Composable
private fun BatteryHero(state: BatteryUiState) {
  val reading = state.reading
  val colors = MaterialTheme.colorScheme
  val density = LocalDensity.current
  val charging = reading?.isCharging == true
  val level by animateFloatAsState((reading?.level ?: 0) / 100f, Motion.gauge(), label = "heroLevel")
  val tint by animateColorAsState(levelColor(reading), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "heroTint")
  val wave by animateFloatAsState(if (charging && (reading?.level ?: 0) < 100 && !LocalReduceMotion.current) 1f else 0f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "heroWave")
  AppCard(container = colors.surfaceContainerHigh, shape = AppShape.hero) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
      val dial = minOf(maxWidth * 0.78f, 264.dp)
      Box(Modifier.size(dial).semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(
          progress = { level },
          modifier = Modifier.size(dial),
          color = tint,
          trackColor = colors.surfaceContainerHighest,
          stroke = with(density) { Stroke(16.dp.toPx(), cap = StrokeCap.Round) },
          trackStroke = with(density) { Stroke(16.dp.toPx(), cap = StrokeCap.Round) },
          amplitude = { wave },
          wavelength = 36.dp,
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Row(verticalAlignment = Alignment.Bottom) {
            RollingText(reading?.level?.toString() ?: "--", Readout.hero)
            Text("%", style = MaterialTheme.typography.headlineMediumEmphasized, color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
          }
          if (reading != null) {
            StatusPill(stringResource(reading.statusLabel), levelColor(reading), dot = reading.isCharging)
          }
        }
      }
    }
    VSpace(16.dp)
    val estimate = when {
      reading == null -> null
      reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
      reading.isCharging -> state.toFullMs?.let { stringResource(R.string.time_to_full, formatDuration(it)) } ?: stringResource(R.string.measuring_charge)
      reading.isPlugged -> stringResource(R.string.plugged_not_charging)
      else -> state.remainingMs?.let { stringResource(R.string.time_left, formatDuration(it)) } ?: stringResource(R.string.measuring_drain)
    }
    if (estimate != null) {
      Text(estimate, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
    if (reading?.isPlugged == true) {
      Text(
        "${stringResource(reading.plugged.label)} · ${stringResource(chargeSpeed(reading.currentMa, reading.powerW, reading.plugged).label)}",
        style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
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
      { m -> StatTile(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW), Icons.Rounded.Bolt, m, shape = Silhouette.SoftBurst) },
      { m -> StatTile(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), Icons.Rounded.Thermostat, m, tint = if (hot) signals.bad else MaterialTheme.colorScheme.tertiary, shape = Silhouette.Sunny) },
      { m -> StatTile(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa), Icons.Rounded.Speed, m, tint = MaterialTheme.colorScheme.secondary, shape = Silhouette.Clover) },
      { m -> StatTile(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv), Icons.Rounded.ElectricMeter, m, tint = MaterialTheme.colorScheme.secondary, shape = Silhouette.Gem) },
    ),
  )
}
