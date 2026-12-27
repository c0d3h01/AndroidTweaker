package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceChips
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals

/** A night window as minutes after midnight. */
private data class NightWindow(val start: Int, val end: Int) {
  fun format(): String = "${start / 60}:%02d–${end / 60}:%02d".format(start % 60, end % 60)
}

private val NIGHT_WINDOWS = listOf(NightWindow(22 * 60, 7 * 60), NightWindow(23 * 60, 7 * 60), NightWindow(0, 8 * 60))

@Composable
internal fun AutoPanel(state: TuneUiState, onAppRules: () -> Unit, model: TuneActions) {
  val auto = state.auto
  val resources = LocalResources.current
  val base = state.selection.profile
  val hasBase = base != null && state.selection.accessMode == AccessMode.ROOT
  val canEdit = state.mode.isRoot
  val rulesEnabled = canEdit && auto.enabled
  fun set(change: (AutoProfileSettings) -> AutoProfileSettings) = model.updateSmart(change)

  RowGroup {
    SwitchRow(
      title = stringResource(R.string.auto_enable),
      checked = auto.enabled,
      onChange = { on -> set { it.copy(enabled = on) } },
      description = stringResource(if (hasBase || auto.enabled) R.string.auto_enable_desc else R.string.auto_needs_profile),
      icon = Icons.Rounded.AutoMode,
      enabled = canEdit && (hasBase || auto.enabled),
    )
  }

  if (auto.enabled) StatusCard(state)

  if (auto.enabled && auto.hasAppRules && !state.smart.usageAccess) {
    AppCard(container = MaterialTheme.colorScheme.tertiaryContainer) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.QueryStats, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
          Text(stringResource(R.string.auto_usage_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
          Text(stringResource(R.string.auto_usage_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
        FilledTonalButton(onClick = model::openUsageAccess) { Text(stringResource(R.string.auto_usage_grant)) }
      }
    }
  }

  SectionHeader(stringResource(R.string.auto_rules))
  RowGroup {
    ChipRow(stringResource(R.string.auto_thermal), stringResource(R.string.auto_thermal_desc)) {
      ChoiceChips(AutoProfileSettings.THERMAL_OPTIONS, auto.thermalLimit, { if (it == 0) resources.getString(R.string.off) else "$it °C" }, { v -> set { it.copy(thermalLimit = v) } }, enabled = rulesEnabled)
    }
    RowDivider()
    ChipRow(stringResource(R.string.auto_low), stringResource(R.string.auto_low_desc)) {
      ChoiceChips(AutoProfileSettings.LOW_BATTERY_OPTIONS, auto.lowBattery, { if (it == 0) resources.getString(R.string.off) else "$it%" }, { v -> set { it.copy(lowBattery = v) } }, enabled = rulesEnabled)
    }
    RowDivider()
    NavRow(
      stringResource(R.string.auto_apps), description = stringResource(R.string.auto_apps_desc), value = pluralApps(auto.apps.size),
      icon = Icons.Rounded.Apps, enabled = rulesEnabled, onClick = onAppRules,
    )
    RowDivider()
    ChipRow(stringResource(R.string.auto_night), stringResource(R.string.auto_night_desc)) {
      val current = if (auto.night) NIGHT_WINDOWS.firstOrNull { it.start == auto.nightStart && it.end == auto.nightEnd } ?: NightWindow(auto.nightStart, auto.nightEnd) else null
      val options = listOf<NightWindow?>(null) + (NIGHT_WINDOWS + listOfNotNull(current)).distinct()
      ChoiceChips(
        options, current, { it?.format() ?: resources.getString(R.string.off) },
        { w -> set { if (w == null) it.copy(night = false) else it.copy(night = true, nightStart = w.start, nightEnd = w.end) } },
        enabled = rulesEnabled,
      )
    }
    RowDivider()
    ChipRow(stringResource(R.string.auto_charging), stringResource(R.string.auto_charging_desc)) {
      ChoiceChips(
        listOf<Profile?>(null) + Profile.entries, auto.charging,
        { it?.let { p -> resources.getString(p.label) } ?: resources.getString(R.string.auto_keep) },
        { p -> set { it.copy(chargingProfile = p?.code ?: -1) } },
        enabled = rulesEnabled,
      )
    }
  }
  Caption(stringResource(R.string.auto_note))
}

@Composable
private fun StatusCard(state: TuneUiState) {
  val smart = state.smart
  AppCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(stringResource(R.string.auto_status_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
      val profile = smart.profile
      if (smart.active && profile != null) {
        StatusPill(
          stringResource(R.string.auto_status_value, stringResource(profile.label), stringResource(smart.reason.label)),
          LocalSignals.current.good, dot = true,
        )
      } else {
        StatusPill(stringResource(R.string.auto_status_paused), MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

@Composable
internal fun ChipRow(title: String, description: String?, chips: @Composable () -> Unit) {
  Column(Modifier.padding(vertical = 12.dp)) {
    Column(Modifier.padding(horizontal = 20.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    VSpace(10.dp)
    chips()
  }
}
