package com.c0d3h01.androidtweaker.feature.tune.advanced

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.domain.logs.LogQuery
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileGroup
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.tuning.TuningFeature
import com.c0d3h01.androidtweaker.domain.tuning.speedRange
import com.c0d3h01.androidtweaker.feature.tune.AccessBanner
import com.c0d3h01.androidtweaker.feature.tune.AdvancedShape
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.LogText
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import kotlinx.coroutines.delay

@Composable
fun AdvancedScreen(onBack: () -> Unit, onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  AdvancedContent(state, model, onBack, onOpen)
}

/** What each profile does to the kernel. */
@Composable
fun AdvancedContent(state: TuneUiState, model: TuneActions, onBack: () -> Unit, onOpen: (Route) -> Unit) {
  var selected by rememberSaveable { mutableStateOf<Profile?>(null) }
  val profile = selected ?: state.selection.profile ?: Profile.BALANCED
  val settings = state.overrides[profile]
  val enabled = TuningFeature.PROFILES.available(state.mode) && !state.engine.busy
  val status = state.statusOf(profile)
  var help by remember { mutableStateOf(false) }
  var report by remember { mutableStateOf(false) }
  fun set(change: (ProfileSettings) -> ProfileSettings) = model.updateProfile(profile, change)

  Page(
    stringResource(R.string.tune_advanced), onBack = onBack, glyph = AdvancedShape,
    dock = { ApplyDock(state, profile, status) { model.apply(profile) } },
  ) {
    if (!state.mode.isRoot) item(key = "access") { AccessBanner(state.mode) }
    item(key = "mode") {
      Section(
        foot = when {
          state.selection.bootApplyPending -> stringResource(R.string.tune_boot_paused)
          status == ProfileStatus.EDITED -> stringResource(R.string.tune_status_edited_note)
          status == ProfileStatus.CLEARED -> stringResource(R.string.tune_status_cleared_note)
          else -> stringResource(R.string.tune_expert_note)
        },
      ) {
        ChoiceRow(stringResource(R.string.tune_mode), Profile.entries, profile, { stringResource(it.label) }, { selected = it }, enabled = state.engine.pendingProfile == null)
      }
      if (profile == Profile.GAMING) Note(stringResource(R.string.profile_gaming_warning), stringResource(R.string.profile_gaming_warning_body))
    }
    item(key = "speed") {
      val edited = settings != ProfileSettings()
      Section(
        stringResource(R.string.tune_speed), action = stringResource(if (edited && enabled) R.string.tune_reset else R.string.about),
        onAction = { if (edited && enabled) set { ProfileSettings() } else help = true },
      ) {
        val speed = profile.speedRange(settings)
        Pad {
          SpeedRow(stringResource(R.string.group_cpu), speed.cpu)
          SpeedRow(stringResource(R.string.group_gpu), speed.gpu)
        }
        LimitRow(R.string.tune_cpu_ceiling, settings.cpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled) { v -> set { it.copy(cpuCeiling = v) } }
        LimitRow(R.string.tune_gpu_ceiling, settings.gpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled) { v -> set { it.copy(gpuCeiling = v) } }
      }
    }
    item(key = "kernel") {
      Section(stringResource(R.string.tune_kernel), foot = if (settings.governor != null) stringResource(R.string.tune_governor_note) else null) {
        val all = ProfileGroup.entries.size
        NavRow(
          stringResource(R.string.tune_groups), accent = settings.enabledCount < all,
          value = if (settings.enabledCount == all) stringResource(R.string.tune_groups_all, all) else stringResource(R.string.tune_groups_some, settings.enabledCount, all),
        ) { onOpen(Route.Groups(profile.code)) }
        ChoiceRow(
          stringResource(R.string.tune_governor), listOf<String?>(null) + state.governors, settings.governor, { it ?: stringResource(R.string.tune_default_short) },
          { v -> set { it.copy(governor = v) } }, enabled = enabled && (state.governors.isNotEmpty() || settings.governor != null),
        )
        LimitRow(R.string.tune_swappiness, settings.swappiness, ProfileSettings.SWAPPINESS_OPTIONS, "", enabled) { v -> set { it.copy(swappiness = v) } }
        LimitRow(R.string.tune_read_ahead, settings.readAheadKb, ProfileSettings.READ_AHEAD_OPTIONS, " KB", enabled) { v -> set { it.copy(readAheadKb = v) } }
        if (profile == Profile.BALANCED) {
          ActionRow(stringResource(R.string.tune_sustained), description = stringResource(R.string.tune_sustained_note), enabled = enabled) {
            set { it.copy(groups = setOf(ProfileGroup.CPU.key), cpuCeiling = 80) }
          }
        }
      }
    }
    item(key = "boot") {
      val rooted = state.selection.accessMode == AccessMode.ROOT
      Section {
        SwitchRow(
          stringResource(R.string.tune_boot_reapply), state.selection.reapplyOnBoot, model::setBootReapply,
          description = stringResource(if (rooted) R.string.tune_boot_reapply_desc else R.string.tune_boot_reapply_locked),
          enabled = rooted || state.selection.reapplyOnBoot,
        )
      }
    }
    state.engine.lastResult?.takeIf { state.engine.lastCommand == EngineCommand.Apply(profile) }?.let { result ->
      item(key = "report") {
        Section {
          NavRow(
            stringResource(R.string.tune_last_result),
            description = result.report?.let { stringResource(R.string.tune_apply_coverage, it.written, it.unchanged, it.failed) },
          ) { report = true }
        }
      }
    }
  }
  if (help) HelpSheet(R.string.tune_limits, R.string.help_limits) { help = false }
  if (report) state.engine.lastResult?.let { ReportSheet(profile, it) { report = false } }
}

/** Appears once there is something to apply, and says when it is done. */
@Composable
private fun ApplyDock(state: TuneUiState, profile: Profile, status: ProfileStatus, onApply: () -> Unit) {
  val busy = state.engine.pendingProfile == profile
  var ran by remember { mutableStateOf(false) }
  var done by remember { mutableStateOf(false) }
  LaunchedEffect(busy, status) {
    if (busy) ran = true else if (ran) {
      ran = false
      if (status == ProfileStatus.ACTIVE) {
        done = true
        delay(1_400)
        done = false
      }
    }
  }
  AnimatedVisibility(
    state.mode.isRoot && (busy || done || status != ProfileStatus.ACTIVE),
    enter = fadeIn(Motion.fade(250)) + scaleIn(Motion.fade(500), 0.9f), exit = fadeOut(Motion.fade(250)) + scaleOut(Motion.fade(500), 0.9f),
  ) {
    PetalButton(
      when {
        busy -> stringResource(R.string.engine_running)
        done -> stringResource(R.string.tune_done)
        status == ProfileStatus.EDITED -> stringResource(R.string.tune_apply_changes)
        else -> stringResource(R.string.tune_apply, stringResource(profile.label))
      },
      busy = busy, enabled = !state.engine.busy, icon = Icons.Check.takeIf { done }, onClick = { if (!done) onApply() },
    )
  }
}

@Composable
private fun SpeedRow(name: String, range: IntRange?) {
  val held = range != null && range.first == range.last
  MeterRow(
    name, range?.let { it.last / 100f }, labelWidth = 40.dp, valueWidth = 104.dp, from = if (held || range == null) 0f else range.first / 100f,
    value = when {
      range == null -> stringResource(R.string.speed_unchanged)
      held -> stringResource(R.string.speed_held, range.last)
      range.first == 0 -> stringResource(R.string.speed_up_to, range.last)
      else -> stringResource(R.string.speed_range, range.first, range.last)
    },
    color = LocalPaint.current.mode.fill,
  )
}

@Composable
private fun LimitRow(title: Int, value: Int?, options: List<Int>, unit: String, enabled: Boolean, onPick: (Int?) -> Unit) =
  ChoiceRow(stringResource(title), listOf<Int?>(null) + options, value, { it?.let { v -> "$v$unit" } ?: stringResource(R.string.tune_default_short) }, onPick, enabled = enabled)

/** What an apply did, and the words of the engine. */
@Composable
private fun ReportSheet(profile: Profile, result: EngineResult, onDismiss: () -> Unit) = Sheet(stringResource(R.string.report_title), onDismiss) {
  val paint = LocalPaint.current
  Lead(stringResource(if (result.ok) R.string.report_body else R.string.report_body_failed, stringResource(profile.label)))
  result.report?.let {
    Section {
      InfoRow(stringResource(R.string.report_written), "${it.written}")
      InfoRow(stringResource(R.string.report_unchanged), "${it.unchanged}")
      InfoRow(stringResource(R.string.report_missing), "${it.missing}", color = paint.warn.takeIf { _ -> it.missing > 0 })
      InfoRow(stringResource(R.string.report_failed), "${it.failed}", color = paint.bad.takeIf { _ -> it.failed > 0 })
    }
  }
  EngineWords(result.output)
}

@Composable
internal fun EngineWords(output: String) = Section(stringResource(R.string.art_details)) {
  val lines = remember(output) { output.takeLast(6_000).lines().filter { it.isNotBlank() } }
  if (lines.isEmpty()) Foot(stringResource(R.string.art_no_packages))
  remember(lines) { LogQuery.rate(lines) }.forEach { LogText(it) }
}
