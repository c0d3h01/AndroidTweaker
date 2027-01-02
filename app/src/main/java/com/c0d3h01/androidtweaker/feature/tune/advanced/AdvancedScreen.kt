package com.c0d3h01.androidtweaker.feature.tune.advanced

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.c0d3h01.androidtweaker.feature.tune.TuneActions
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Locked
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.NeedTag
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.LogText
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.rows.TextCell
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

  val need = Need.ROOT.unmet(state.mode)
  Page(
    stringResource(R.string.tune_advanced), onBack = onBack, actions = {
      NeedTag(need)
      RoundButton(Icons.Info, stringResource(R.string.help_page)) { help = true }
    },
    dock = { ApplyDock(state, profile, status) { model.apply(profile) } },
  ) {
    item(key = "mode") {
      Chips(stringResource(R.string.tune_mode), Profile.entries, profile, { stringResource(it.label) }, { selected = it }, Modifier.padding(bottom = 8.dp), enabled = state.engine.pendingProfile == null)
      if (profile == Profile.GAMING) Note(stringResource(R.string.profile_gaming_warning), stringResource(R.string.profile_gaming_warning_body))
      val speed = profile.speedRange(settings)
      Column(Modifier.padding(top = 4.dp, bottom = PAGE_END)) {
        SpeedRow(stringResource(R.string.group_cpu), speed.cpu)
        SpeedRow(stringResource(R.string.group_gpu), speed.gpu)
      }
    }
    item(key = "limits") {
      val edited = settings != ProfileSettings() && enabled
      Section(
        stringResource(R.string.tune_limits), action = if (edited) stringResource(R.string.tune_reset) else null, onAction = { set { ProfileSettings() } },
        foot = when {
          state.selection.bootApplyPending -> stringResource(R.string.tune_boot_paused)
          status == ProfileStatus.EDITED -> stringResource(R.string.tune_status_edited_note)
          status == ProfileStatus.CLEARED -> stringResource(R.string.tune_status_cleared_note)
          settings.governor != null -> stringResource(R.string.tune_governor_note)
          else -> stringResource(R.string.tune_expert_note)
        },
      ) {
          CellGrid(
            listOf(R.string.tune_cpu_ceiling, R.string.tune_gpu_ceiling, R.string.tune_governor, R.string.tune_swappiness, R.string.tune_read_ahead, R.string.tune_groups),
          ) { title, place ->
            // What a mode changes can be read without access.
            Locked(need.takeIf { title != R.string.tune_groups }, place) {
              val modifier = Modifier.fillMaxWidth()
              when (title) {
              R.string.tune_cpu_ceiling -> LimitCell(title, settings.cpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled, modifier) { v -> set { it.copy(cpuCeiling = v) } }
              R.string.tune_gpu_ceiling -> LimitCell(title, settings.gpuCeiling, ProfileSettings.CEILING_OPTIONS, "%", enabled, modifier) { v -> set { it.copy(gpuCeiling = v) } }
              R.string.tune_governor -> PickCell(
                stringResource(title), listOf<String?>(null) + state.governors, settings.governor, { it ?: stringResource(R.string.tune_default_short) },
                { v -> set { it.copy(governor = v) } }, modifier, changed = settings.governor != null, enabled = enabled && (state.governors.isNotEmpty() || settings.governor != null),
              )
              R.string.tune_swappiness -> LimitCell(title, settings.swappiness, ProfileSettings.SWAPPINESS_OPTIONS, "", enabled, modifier) { v -> set { it.copy(swappiness = v) } }
              R.string.tune_read_ahead -> LimitCell(title, settings.readAheadKb, ProfileSettings.READ_AHEAD_OPTIONS, " KB", enabled, modifier) { v -> set { it.copy(readAheadKb = v) } }
              else -> {
                val all = ProfileGroup.entries.size
                TextCell(
                  stringResource(title), if (settings.enabledCount == all) stringResource(R.string.tune_groups_all, all) else stringResource(R.string.tune_groups_some, settings.enabledCount, all),
                  modifier, changed = settings.enabledCount < all,
                ) { onOpen(Route.Groups(profile.code)) }
              }
              }
            }
          }
      }
    }
    item(key = "boot") {
      val rooted = state.selection.accessMode == AccessMode.ROOT
      Section {
        Locked(need) {
          if (profile == Profile.BALANCED) {
            ActionRow(stringResource(R.string.tune_sustained), description = stringResource(R.string.tune_sustained_note), enabled = enabled) {
              set { it.copy(groups = setOf(ProfileGroup.CPU.key), cpuCeiling = 80) }
            }
          }
          SwitchRow(
            stringResource(R.string.tune_boot_reapply), state.selection.reapplyOnBoot, model::setBootReapply,
            description = stringResource(if (rooted) R.string.tune_boot_reapply_desc else R.string.tune_boot_reapply_locked),
            enabled = rooted || state.selection.reapplyOnBoot,
          )
        }
        state.engine.lastResult?.takeIf { state.engine.lastCommand == EngineCommand.Apply(profile) }?.let { result ->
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
    name, range?.let { it.last / 100f }, labelWidth = 34.dp, valueWidth = 92.dp, from = if (held || range == null) 0f else range.first / 100f,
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
private fun LimitCell(title: Int, value: Int?, options: List<Int>, unit: String, enabled: Boolean, modifier: Modifier, onPick: (Int?) -> Unit) = PickCell(
  stringResource(title), listOf<Int?>(null) + options, value, { it?.let { v -> "$v$unit" } ?: stringResource(R.string.tune_default_short) }, onPick, modifier, changed = value != null, enabled = enabled,
)

/** What an apply did, and the words of the engine. */
@Composable
private fun ReportSheet(profile: Profile, result: EngineResult, onDismiss: () -> Unit) = Sheet(stringResource(R.string.report_title), onDismiss) {
  val paint = LocalPaint.current
  Lead(stringResource(if (result.ok) R.string.report_body else R.string.report_body_failed, stringResource(profile.label)))
  result.report?.let {
    Section {
      StatGrid(
        listOfNotNull(
          Stat(stringResource(R.string.report_written), "${it.written}"),
          Stat(stringResource(R.string.report_unchanged), "${it.unchanged}"),
          Stat(stringResource(R.string.report_missing), "${it.missing}", color = paint.warn.takeIf { _ -> it.missing > 0 }),
          Stat(stringResource(R.string.report_failed), "${it.failed}", color = paint.bad.takeIf { _ -> it.failed > 0 }),
        ),
        columns = 2,
      )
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
