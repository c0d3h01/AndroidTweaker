package com.c0d3h01.androidtweaker.feature.tune

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.ValueRow
import com.c0d3h01.androidtweaker.ui.text.label

/** A night window as minutes after midnight. */
private data class NightWindow(val start: Int, val end: Int) {
  fun label(resources: Resources): String = resources.getString(R.string.auto_night_window, start / 60, start % 60, end / 60, end % 60)
}

private val NIGHT_WINDOWS = listOf(NightWindow(22 * 60, 7 * 60), NightWindow(23 * 60, 7 * 60), NightWindow(0, 8 * 60))

/** Smart switching: what runs now, then the rules in the order they win. */
@Composable
internal fun AutoPanel(state: TuneUiState, model: TuneActions, onOpen: (Route) -> Unit) {
  val auto = state.auto
  val resources = LocalResources.current
  val base = state.selection.profile
  val hasBase = base != null && state.selection.accessMode == AccessMode.ROOT
  val canEdit = state.mode.isRoot
  val enabled = canEdit && auto.enabled
  val off = stringResource(R.string.off)
  fun set(change: (AutoProfileSettings) -> AutoProfileSettings) = model.updateSmart(change)

  RowGroup {
    SwitchRow(
      stringResource(R.string.auto_enable), auto.enabled, { on -> set { it.copy(enabled = on) } },
      description = when {
        auto.enabled -> state.smart.profile?.takeIf { state.smart.active }
          ?.let { stringResource(R.string.auto_status_value, stringResource(it.label), stringResource(state.smart.reason.label)) }
          ?: stringResource(R.string.auto_status_paused)
        hasBase -> stringResource(R.string.auto_enable_desc)
        else -> stringResource(R.string.auto_needs_profile)
      },
      enabled = canEdit && (hasBase || auto.enabled),
    )
    if (auto.enabled && auto.hasAppRules && !state.smart.usageAccess) {
      RowDivider()
      NavRow(
        stringResource(R.string.auto_usage_title), description = stringResource(R.string.auto_usage_body),
        value = stringResource(R.string.auto_usage_grant), accent = true, onClick = model::openUsageAccess,
      )
    }
  }

  SectionHeader(stringResource(R.string.auto_rules))
  RowGroup {
    ChoiceRow(
      stringResource(R.string.auto_thermal), AutoProfileSettings.THERMAL_OPTIONS, auto.thermalLimit,
      { if (it == 0) off else "$it °C" }, { v -> set { it.copy(thermalLimit = v) } },
      description = stringResource(R.string.auto_thermal_short), sheetNote = stringResource(R.string.auto_thermal_desc), enabled = enabled,
    )
    RowDivider()
    ChoiceRow(
      stringResource(R.string.auto_low), AutoProfileSettings.LOW_BATTERY_OPTIONS, auto.lowBattery,
      { if (it == 0) off else "$it%" }, { v -> set { it.copy(lowBattery = v) } },
      description = stringResource(R.string.auto_low_short), sheetNote = stringResource(R.string.auto_low_desc), enabled = enabled,
    )
    RowDivider()
    NavRow(
      stringResource(R.string.auto_apps), description = stringResource(R.string.auto_apps_desc),
      value = pluralApps(auto.apps.size), accent = auto.hasAppRules, enabled = enabled,
    ) { onOpen(Route.AppRules) }
    RowDivider()
    ChoiceRow(
      stringResource(R.string.auto_night), listOf<NightWindow?>(null) + NIGHT_WINDOWS,
      if (auto.night) NightWindow(auto.nightStart, auto.nightEnd) else null, { it?.label(resources) ?: off },
      { w -> set { if (w == null) it.copy(night = false) else it.copy(night = true, nightStart = w.start, nightEnd = w.end) } },
      description = stringResource(R.string.auto_night_desc), enabled = enabled,
    )
    RowDivider()
    ChoiceRow(
      stringResource(R.string.auto_charging), listOf<Profile?>(null) + Profile.entries, auto.charging,
      { resources.getString(it?.label ?: R.string.auto_keep) }, { p -> set { it.copy(chargingProfile = p?.code ?: -1) } },
      description = stringResource(R.string.auto_charging_desc), enabled = enabled,
    )
    RowDivider()
    ValueRow(stringResource(R.string.auto_otherwise), base?.let { stringResource(it.label) } ?: "—", stringResource(R.string.auto_otherwise_desc))
  }
  Caption(stringResource(R.string.auto_note))
}
