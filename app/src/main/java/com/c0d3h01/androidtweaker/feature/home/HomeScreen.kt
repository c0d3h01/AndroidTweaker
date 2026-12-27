package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.AccessAction
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.MemoryStats
import com.c0d3h01.androidtweaker.domain.device.hottest
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.battery.levelColor
import com.c0d3h01.androidtweaker.feature.tune.ProfileSwitch
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.HeaderAction
import com.c0d3h01.androidtweaker.ui.components.LevelReadout
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Stat
import com.c0d3h01.androidtweaker.ui.components.StatGroup
import com.c0d3h01.androidtweaker.ui.components.TickBar
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import kotlin.math.roundToInt

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  HomeContent(state, onOpen, model)
}

@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  ScreenScaffold(stringResource(R.string.app_name), actions = { AccessAction(state.mode) }) {
    state.update?.let { info ->
      item(key = "update") {
        RowGroup {
          NavRow(
            stringResource(R.string.home_update_title, info.version.toString()), description = stringResource(R.string.home_update_body),
            value = stringResource(R.string.home_update_action), accent = true,
          ) { onOpen(Route.Settings) }
        }
      }
    }
    item(key = "battery") { BatteryGroup(state) { onOpen(Route.Battery(showUsage = true)) } }
    item(key = "profiles") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.home_profile)) { HeaderAction(stringResource(R.string.home_edit)) { onOpen(Route.Tune(0)) } }
        ProfileSwitch(state.runningProfile, model::apply, pending = state.engine.pendingProfile)
        when {
          state.ruleProfile != null -> Caption(stringResource(R.string.home_smart, stringResource(state.smart.reason.label)))
          state.profileStatus == ProfileStatus.CLEARED -> Caption(stringResource(R.string.tune_status_cleared_note))
          state.profileStatus == ProfileStatus.EDITED -> Caption(stringResource(R.string.tune_status_edited_note))
          state.smart.active && state.smart.reason != AutoReason.BASE -> Caption(stringResource(R.string.home_smart, stringResource(state.smart.reason.label)))
        }
      }
    }
    item(key = "system") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.home_system)) { HeaderAction(stringResource(R.string.device_live_monitor)) { onOpen(Route.Monitor) } }
        val snap = state.snapshot
        // Some phones name none of their sensors after the CPU: show the hottest one, by its name.
        val cpu = snap?.thermal?.hottest("CPU")
        val other = if (cpu == null) snap?.thermal?.maxByOrNull { it.tempC } else null
        StatGroup(
          listOf(
            Stat(stringResource(R.string.home_cpu_speed), snap?.cpu?.averageLoad?.let { "${(it * 100).toInt()}%" } ?: "—"),
            Stat(other?.name ?: stringResource(R.string.home_cpu_temp), formatTemp(cpu ?: other?.tempC)),
            Stat(stringResource(R.string.device_memory), snap?.memory?.let(::usedOfTotal) ?: "—"),
          ),
          onClick = { onOpen(Route.Monitor) },
        )
      }
    }
    item(key = "actions") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.home_quick_actions))
        RowGroup {
          Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            QuickAction(stringResource(R.string.clean_ram), Icons.Outlined.Memory, EngineCommand.Clean(CleanTarget.RAM), state, model)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            QuickAction(stringResource(R.string.clean_cache), Icons.Outlined.CleaningServices, EngineCommand.Clean(CleanTarget.CACHE), state, model)
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            QuickAction(stringResource(R.string.home_doze_now), Icons.Outlined.Bedtime, EngineCommand.DozeNow, state, model)
          }
        }
      }
    }
  }
}

/** Such as "10 / 16 GB". */
private fun usedOfTotal(memory: MemoryStats): String {
  fun gb(bytes: Long) = (bytes / (1L shl 30).toDouble()).roundToInt()
  return "${gb(memory.usedBytes)} / ${gb(memory.totalBytes)}\u00A0GB"
}

@Composable
private fun BatteryGroup(state: HomeUiState, onClick: () -> Unit) {
  val reading = state.reading
  val charging = reading?.isCharging == true
  RowGroup(Modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      LevelReadout(
        reading?.level, stringResource(reading?.statusLabel ?: R.string.status_reading),
        detail = when {
          charging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
          state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
          charging -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
          else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
        },
      )
      TickBar(reading?.level?.let { it / 100f }, color = levelColor(reading?.level))
    }
    RowDivider()
    StatGroup(
      listOf(
        Stat(stringResource(R.string.battery_power), formatPower(reading?.powerW)),
        Stat(stringResource(R.string.home_battery_temp), formatTemp(reading?.tempC)),
      ),
      columns = 2,
    )
  }
}

@Composable
private fun RowScope.QuickAction(label: String, icon: ImageVector, command: EngineCommand, state: HomeUiState, model: HomeActions) {
  val haptic = rememberHaptic()
  Column(
    Modifier.weight(1f).fillMaxHeight()
      .clickable(role = Role.Button) {
        haptic(HapticFeedbackType.ContextClick)
        model.run(command)
      }
      .heightIn(min = 64.dp).padding(horizontal = 6.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
  ) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
      if (state.engine.running == command) BusyIndicator() else Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
  }
}
