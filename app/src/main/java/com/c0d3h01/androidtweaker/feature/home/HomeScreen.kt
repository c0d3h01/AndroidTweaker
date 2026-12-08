package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.feature.battery.levelColor
import com.c0d3h01.androidtweaker.feature.tune.icon
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RingGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Sparkline
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.TileGrid
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  HomeContent(state, onOpen, model)
}

@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val showAccess = LocalShowAccess.current
  val signals = LocalSignals.current
  val reading = state.reading

  ScreenScaffold(
    title = stringResource(R.string.app_name),
    subtitle = state.snapshot?.device?.let { listOfNotNull(it.manufacturer, it.model).joinToString(" ") },
    actions = {
      Box(
        Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = showAccess),
        contentAlignment = Alignment.Center,
      ) {
        StatusPill(stringResource(state.mode.label), if (state.mode.isRoot) signals.good else if (state.mode.hasShell) signals.info else MaterialTheme.colorScheme.error, dot = state.mode.hasShell)
      }
    },
  ) {
    state.update?.let { info ->
      item(key = "update") {
        AppCard(onClick = { onOpen(Route.Settings) }, container = MaterialTheme.colorScheme.primaryContainer) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NewReleases, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
              Text(stringResource(R.string.home_update_title, info.version.toString()), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
              Text(stringResource(R.string.home_update_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(stringResource(R.string.home_update_action), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
          }
        }
      }
    }
    item(key = "battery") {
      AppCard(onClick = { onOpen(Route.Battery(showUsage = true)) }, container = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Box(contentAlignment = Alignment.Center) {
            RingGauge(reading?.level?.div(100f), levelColor(reading), size = 104.dp, stroke = 11.dp)
            RollingText(reading?.level?.let { "$it%" } ?: "—", Readout.medium)
          }
          Column(Modifier.weight(1f).padding(start = 20.dp)) {
            Text(stringResource(R.string.home_battery_usage), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(reading?.let { stringResource(it.statusLabel) } ?: stringResource(R.string.status_reading), style = MaterialTheme.typography.titleMedium)
            Text(
              when {
                state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
                reading?.isCharging == true -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
                else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
              },
              style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VSpace(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              Text(formatTemp(reading?.tempC), style = Readout.small)
              Text(formatPower(reading?.powerW), style = Readout.small)
            }
          }
        }
      }
    }
    item(key = "profiles") {
      SectionHeader(stringResource(R.string.home_quick_profile)) {
        TextButton(onClick = { onOpen(Route.Tune(1)) }) { Text(stringResource(R.string.home_all_tweaks)) }
      }
      Text(
        stringResource(R.string.home_profile_benefit),
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Profile.entries.forEach { p ->
          QuickProfile(
            profile = p,
            active = state.selection.profile == p,
            pending = state.engine.pendingProfile == p,
            modifier = Modifier.weight(1f),
            onClick = { model.apply(p) },
          )
        }
      }
    }
    item(key = "actions") {
      SectionHeader(stringResource(R.string.home_quick_actions))
      TileGrid(
        listOf(
          { m -> QuickAction(stringResource(R.string.clean_ram), Icons.Rounded.Memory, m, state.engine.running == EngineCommand.Clean(CleanTarget.RAM)) { model.run(EngineCommand.Clean(CleanTarget.RAM)) } },
          { m -> QuickAction(stringResource(R.string.clean_cache), Icons.Rounded.CleaningServices, m, state.engine.running == EngineCommand.Clean(CleanTarget.CACHE)) { model.run(EngineCommand.Clean(CleanTarget.CACHE)) } },
          { m -> QuickAction(stringResource(R.string.home_doze_now), Icons.Rounded.Bedtime, m, state.engine.running == EngineCommand.DozeNow) { model.run(EngineCommand.DozeNow) } },
          { m -> QuickAction(stringResource(R.string.home_reapply_features), Icons.Rounded.SettingsSuggest, m, state.engine.running == EngineCommand.Feature) { model.run(EngineCommand.Feature) } },
        ),
      )
    }
    item(key = "system") {
      SectionHeader(stringResource(R.string.home_system)) {
        TextButton(onClick = { onOpen(Route.Device) }) { Text(stringResource(R.string.home_device_details)) }
      }
      val snap = state.snapshot
      AppCard(onClick = { onOpen(Route.Monitor) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_cpu_load), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RollingText(snap?.cpu?.averageLoad?.let { "${(it * 100).toInt()}%" } ?: "—", Readout.large)
          }
          Sparkline(state.cpuTrend, MaterialTheme.colorScheme.primary, Modifier.weight(1.4f), height = 48.dp)
        }
        VSpace(14.dp)
        val mem = snap?.memory
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Memory, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
          Text(stringResource(R.string.device_memory), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp).weight(1f))
          Text(mem?.let { "${formatBytes(it.usedBytes)} / ${formatBytes(it.totalBytes)}" } ?: "—", style = Readout.small)
        }
        VSpace(6.dp)
        LinearMeter(mem?.usedFraction, MaterialTheme.colorScheme.secondary)
        VSpace(14.dp)
        val hot = snap?.thermal?.maxByOrNull { it.tempC }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Thermostat, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
          Text(hot?.name ?: stringResource(R.string.device_hottest), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp).weight(1f))
          Text(formatTemp(hot?.tempC), style = Readout.small)
        }
      }
    }
  }
}

@Composable
private fun QuickProfile(profile: Profile, active: Boolean, pending: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val c = MaterialTheme.colorScheme
  val container by animateColorAsState(if (active) c.primary else c.surfaceContainerHigh, Motion.effects(), label = "qp")
  val content by animateColorAsState(if (active) c.onPrimary else c.onSurface, Motion.effects(), label = "qpc")
  val interaction = rememberInteraction()
  val haptic = rememberHaptic()
  Surface(
    onClick = {
      haptic(HapticFeedbackType.Confirm)
      onClick()
    },
    modifier = modifier.height(76.dp).pressScale(interaction),
    shape = MaterialTheme.shapes.large,
    color = container,
    contentColor = content,
    interactionSource = interaction,
  ) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      if (pending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = content) else Icon(profile.icon, null, Modifier.size(20.dp))
      Text(stringResource(profile.label), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier, running: Boolean, onClick: () -> Unit) {
  AppCard(modifier = modifier, onClick = onClick, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (running) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
      Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp), maxLines = 2)
    }
  }
}
