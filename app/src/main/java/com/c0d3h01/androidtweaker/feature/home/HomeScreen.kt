package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.feature.tune.pages.LimitWord
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.justDone
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.LevelHeader
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.upTo

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  HomeContent(state, onOpen, model)
}

/** The battery as a number and as a flower, the profile that runs, and one sentence about the phone. */
@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val shown = state.engine.pendingProfile ?: state.runningProfile
  Page(stringResource(R.string.nav_home), plain = true) {
    if (!state.mode.hasShell) {
      item(key = "access") {
        Note(stringResource(R.string.home_connect_title), stringResource(R.string.home_connect_body), icon = Icons.Plug, action = stringResource(R.string.access_connect), onAction = LocalShowAccess.current)
      }
    }
    state.update?.let { info ->
      item(key = "update") {
        Note(
          stringResource(R.string.home_update_title, info.version.toString()), stringResource(R.string.home_update_body),
          icon = Icons.Down, action = stringResource(R.string.home_update_action),
        ) { onOpen(Route.Settings) }
      }
    }
    item(key = "battery") { Level(state) }
    item(key = "flower") {
      Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BatteryFlower(
          state.reading?.level, shown, Modifier.widthIn(max = 330.dp), charging = state.reading?.isCharging == true,
          chargeLimit = if (state.mode.isRoot) state.chargeLimit else 0, onSelect = model::apply,
        )
      }
    }
    item(key = "profile") {
      Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(shown?.label ?: R.string.home_no_profile), style = Type.name.upTo(1.6f), color = LocalPaint.current.mode.text, textAlign = TextAlign.Center)
        Text(profileNote(state, shown), style = Type.value, color = LocalPaint.current.ink2, textAlign = TextAlign.Center)
      }
    }
    item(key = "profiles") { ProfileFlowers(shown, model::apply) }
    item(key = "sentence") { PhoneSentence(state, onOpen, model) }
  }
}

/** Why this profile runs, or what it is for. */
@Composable
private fun profileNote(state: HomeUiState, shown: Profile?): String = when {
  state.engine.pendingProfile != null -> stringResource(R.string.home_switching)
  state.ruleProfile != null -> stringResource(R.string.home_smart, stringResource(state.smart.reason.label))
  state.profileStatus == ProfileStatus.CLEARED -> stringResource(R.string.tune_status_cleared_note)
  state.profileStatus == ProfileStatus.EDITED -> stringResource(R.string.tune_status_edited_note)
  state.smart.active && state.smart.reason != AutoReason.BASE -> stringResource(R.string.home_smart, stringResource(state.smart.reason.label))
  else -> stringResource(shown?.description ?: R.string.home_pick_profile)
}

@Composable
private fun Level(state: HomeUiState) {
  val reading = state.reading
  LevelHeader(
    reading?.level,
    when {
      reading == null -> stringResource(R.string.status_reading)
      reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
      state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
      reading.isCharging -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
      else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
    },
    reading?.let { stringResource(it.statusLabel) }, Modifier.padding(bottom = 6.dp),
  )
}

/** Every profile as its own small pattern. Two to a row where the names need it. */
@Composable
private fun ProfileFlowers(selected: Profile?, onSelect: (Profile) -> Unit) {
  val haptic = rememberHaptic()
  val paint = LocalPaint.current
  val measurer = rememberTextMeasurer()
  val style = Type.tab.copy(fontSize = 13.5.sp)
  val names = Profile.entries.associateWith { stringResource(it.label) }
  val widest = with(LocalDensity.current) { names.values.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp() }
  BoxWithConstraints(Modifier.rowOut().fillMaxWidth().padding(bottom = 22.dp)) {
    val perRow = listOf(4, 2).firstOrNull { maxWidth / it >= widest + 2.dp } ?: 1
    Column(Modifier.selectableGroup()) {
      Profile.entries.chunked(perRow).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
          row.forEach { profile ->
            val active = profile == selected
            val interaction = rememberInteraction()
            val scale by animateFloatAsState(if (active) 1.14f else 1f, motionOrSnap(Motion.pop(500)), label = "profileScale")
            val color by animateColorAsState(if (active) paint.ink else paint.ink2, Motion.fade(300), label = "profileName")
            Column(
              Modifier.weight(1f).pressScale(interaction, 0.92f)
                .selectable(active, interaction, indication = null, role = Role.RadioButton) {
                  haptic(HapticFeedbackType.SegmentTick)
                  onSelect(profile)
                }
                .padding(vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Bloom(profile.bloom, paint.of(profile).fill.takeIf { active }, Modifier.size(52.dp).graphicsLayer { scaleX = scale; scaleY = scale })
              Text(names.getValue(profile), style = style, color = color, maxLines = 1)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PhoneSentence(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val warmth = state.warmth
  Sentence(small = true, gap = PAGE_END) {
    if (state.mode.isRoot) {
      words(stringResource(R.string.home_say_stops))
      LimitWord(state.chargeLimit, !state.engine.busy, model::setChargeLimit)
    }
    if (warmth != null) {
      words(stringResource(if (state.mode.isRoot) R.string.home_say_and_phone else R.string.home_say_phone))
      petal(stringResource(warmth.label)) { onOpen(Route.Feature(FeatureCategory.HEAT.name)) }
    }
    val free = EngineCommand.Clean(CleanTarget.RAM)
    petal(stringResource(R.string.home_free_memory), busy = state.engine.running == free, done = state.engine.justDone(free)) { model.run(free) }
  }
}
