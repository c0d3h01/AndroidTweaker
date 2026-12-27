package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.speedRange
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.FeatureInfo
import com.c0d3h01.androidtweaker.ui.components.HeaderAction
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.RowDivider
import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.TickBar
import com.c0d3h01.androidtweaker.ui.components.WarningNote
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
internal fun ProfilesPanel(state: TuneUiState, profile: Profile, onSelect: (Profile) -> Unit, model: TuneActions, onOpen: (Route) -> Unit) {
  val settings = state.overrides[profile]
  val enabled = TuningFeature.PROFILES.available(state.mode) && !state.engine.busy
  val status = state.statusOf(profile)
  fun set(change: (ProfileSettings) -> ProfileSettings) = model.updateProfile(profile, change)

  ProfileSwitch(profile, onSelect, pending = state.engine.pendingProfile)
  AppCard {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(stringResource(profile.description), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      when {
        state.engine.pendingProfile == profile -> StatusPill(stringResource(R.string.engine_running), MaterialTheme.colorScheme.primary)
        status == ProfileStatus.ACTIVE -> StatusPill(stringResource(R.string.tune_active), MaterialTheme.colorScheme.primary)
        status == ProfileStatus.EDITED -> StatusPill(stringResource(R.string.tune_edited), LocalSignals.current.warn)
        status == ProfileStatus.CLEARED -> StatusPill(stringResource(R.string.tune_cleared), LocalSignals.current.warn)
      }
    }
    val speed = profile.speedRange(settings)
    SpeedRow(stringResource(R.string.group_cpu), speed.cpu)
    SpeedRow(stringResource(R.string.group_gpu), speed.gpu)
  }
  if (profile == Profile.GAMING) WarningNote(stringResource(R.string.profile_gaming_warning), stringResource(R.string.profile_gaming_warning_body))
  when (status) {
    ProfileStatus.EDITED -> Caption(stringResource(R.string.tune_status_edited_note))
    ProfileStatus.CLEARED -> Caption(stringResource(R.string.tune_status_cleared_note))
    else -> Unit
  }
  if (state.selection.bootApplyPending) Caption(stringResource(R.string.tune_boot_paused))
  state.engine.lastResult?.takeIf { state.engine.lastCommand == EngineCommand.Apply(profile) }?.report?.let { report ->
    var details by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Caption(stringResource(R.string.tune_apply_coverage, report.written, report.unchanged, report.missing, report.failed), Modifier.weight(1f))
      HeaderAction(stringResource(R.string.art_details)) { details = !details }
    }
    if (details) Text(state.engine.lastResult.output, style = Readout.code, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }

  SectionHeader(stringResource(R.string.tune_adjust, stringResource(profile.label))) {
    FeatureInfo(R.string.tune_limits, R.string.help_limits)
    HeaderAction(stringResource(R.string.tune_reset), enabled = enabled && settings != ProfileSettings()) { set { ProfileSettings() } }
  }
  RowGroup {
    val all = ProfileGroup.entries.size
    NavRow(
      stringResource(R.string.tune_groups), accent = settings.enabledCount < all,
      value = if (settings.enabledCount == all) stringResource(R.string.tune_groups_all, all) else stringResource(R.string.tune_groups_some, settings.enabledCount, all),
    ) { onOpen(Route.Groups(profile.code)) }
    RowDivider()
    val default = stringResource(R.string.tune_default_short)
    ChoiceRow(
      stringResource(R.string.tune_governor), listOf<String?>(null) + state.governors, settings.governor, { it ?: default },
      { v -> set { it.copy(governor = v) } },
      sheetNote = stringResource(R.string.tune_governor_note), enabled = enabled && (state.governors.isNotEmpty() || settings.governor != null),
    )
    RowDivider()
    LimitRow(R.string.tune_cpu_ceiling, settings.cpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled) { v -> set { it.copy(cpuCeiling = v) } }
    RowDivider()
    LimitRow(R.string.tune_gpu_ceiling, settings.gpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled) { v -> set { it.copy(gpuCeiling = v) } }
    RowDivider()
    LimitRow(R.string.tune_swappiness, settings.swappiness, ProfileSettings.SWAPPINESS_OPTIONS, "", enabled) { v -> set { it.copy(swappiness = v) } }
    RowDivider()
    LimitRow(R.string.tune_read_ahead, settings.readAheadKb, ProfileSettings.READ_AHEAD_OPTIONS, " KB", enabled) { v -> set { it.copy(readAheadKb = v) } }
    RowDivider()
    val rooted = state.selection.accessMode == AccessMode.ROOT
    SwitchRow(
      stringResource(R.string.tune_boot_reapply), state.selection.reapplyOnBoot, model::setBootReapply,
      description = stringResource(if (rooted) R.string.tune_boot_reapply_desc else R.string.tune_boot_reapply_locked),
      enabled = rooted || state.selection.reapplyOnBoot,
    )
  }
  if (profile == Profile.BALANCED) {
    RowGroup {
      ActionRow(stringResource(R.string.tune_sustained), running = false, enabled = enabled, description = stringResource(R.string.tune_sustained_note)) {
        set { it.copy(groups = setOf(ProfileGroup.CPU.key), cpuCeiling = 80) }
      }
    }
  }
}

@Composable
private fun SpeedRow(name: String, range: IntRange?) {
  Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.widthIn(min = 40.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TickBar(range?.let { it.last / 100f }, Modifier.weight(1f), from = (range?.first ?: 0) / 100f, height = 12.dp)
    Text(
      when {
        range == null -> stringResource(R.string.speed_unchanged)
        range.first == range.last -> stringResource(R.string.speed_held, range.last)
        range.first == 0 -> stringResource(R.string.speed_up_to, range.last)
        else -> stringResource(R.string.speed_range, range.first, range.last)
      },
      Modifier.padding(start = 12.dp).width(SPEED_WIDTH), style = Readout.small, textAlign = TextAlign.End,
    )
  }
}

private val SPEED_WIDTH = 96.dp

@Composable
private fun LimitRow(title: Int, value: Int?, options: List<Int>, unit: String, enabled: Boolean, onPick: (Int?) -> Unit) {
  val default = LocalResources.current.getString(R.string.tune_default_short)
  ChoiceRow(stringResource(title), listOf<Int?>(null) + options, value, { it?.let { v -> "$v$unit" } ?: default }, onPick, enabled = enabled)
}
