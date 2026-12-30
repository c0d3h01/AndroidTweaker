package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.tune.FeatureCategory
import com.c0d3h01.androidtweaker.ui.components.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.Bloom
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.Sentence
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalModeFill
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout
import com.c0d3h01.androidtweaker.ui.theme.petal

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  HomeContent(state, onOpen, model)
}

/** The battery as a number and as a flower, the profile that runs, and one sentence about the phone. */
@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val shown = state.engine.pendingProfile ?: state.runningProfile
  ScreenScaffold(null) {
    if (!state.mode.hasShell) {
      item(key = "access") {
        Note(stringResource(R.string.home_connect_title), stringResource(R.string.home_connect_body), stringResource(R.string.access_connect), LocalShowAccess.current)
      }
    }
    state.update?.let { info ->
      item(key = "update") {
        Note(stringResource(R.string.home_update_title, info.version.toString()), stringResource(R.string.home_update_body), stringResource(R.string.home_update_action)) { onOpen(Route.Settings) }
      }
    }
    item(key = "battery") { Level(state) { onOpen(Route.Battery(showUsage = true)) } }
    item(key = "flower") {
      Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        BatteryFlower(
          state.reading?.level, shown, state.reading?.isCharging == true, if (state.mode.isRoot) state.chargeLimit else 0, model::apply,
          Modifier.widthIn(max = 330.dp),
        )
      }
    }
    item(key = "profile") {
      Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          stringResource(shown?.label ?: R.string.home_no_profile), style = MaterialTheme.typography.headlineSmallEmphasized,
          color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
        )
        Text(profileNote(state, shown), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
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

/** Something to do before the rest of the page. */
@Composable
private fun Note(title: String, body: String, action: String, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clip(petal(30.dp, 8.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(start = 18.dp, top = 14.dp, end = 14.dp, bottom = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMediumEmphasized)
      Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Button(onClick, shape = petal(22.dp, 7.dp)) { Text(action, style = MaterialTheme.typography.titleMediumEmphasized) }
  }
}

@Composable
private fun Level(state: HomeUiState, onClick: () -> Unit) {
  val reading = state.reading
  val charging = reading?.isCharging == true
  // This large it needs no help from the font size, and it must leave room for the words beside it.
  val size = with(LocalDensity.current) { (if (LocalConfiguration.current.screenWidthDp < 360) 72.dp else 92.dp).toSp() }
  val style = TextStyle(
    fontFamily = Readout.hero.fontFamily, fontWeight = Readout.hero.fontWeight, fontSize = size, lineHeight = size, letterSpacing = size * -0.06f,
    fontFeatureSettings = Readout.hero.fontFeatureSettings,
  )
  Row(
    Modifier.clip(petal(28.dp, 8.dp)).clickable(role = Role.Button, onClick = onClick).padding(end = 8.dp),
    verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    val accent = LocalModeFill.current
    Text(
      buildAnnotatedString {
        append(reading?.level?.toString() ?: "—")
        if (reading?.level != null) withStyle(style.toSpanStyle().copy(color = accent, fontSize = size * 0.42f, letterSpacing = size * 0.02f)) { append("%") }
      },
      style = style,
    )
    Column(Modifier.weight(1f, fill = false).padding(bottom = 12.dp)) {
      Text(stringResource(reading?.statusLabel ?: R.string.status_reading), style = MaterialTheme.typography.titleMediumEmphasized)
      Text(
        when {
          charging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
          state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
          charging -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
          else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
        },
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Every profile as its own small pattern. Two to a row where the names need it. */
@Composable
private fun ProfileFlowers(selected: Profile?, onSelect: (Profile) -> Unit) {
  val haptic = rememberHaptic()
  val measurer = rememberTextMeasurer()
  val style = MaterialTheme.typography.labelLargeEmphasized
  val names = Profile.entries.associateWith { stringResource(it.label) }
  val widest = with(LocalDensity.current) { names.values.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp() }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val perRow = if (maxWidth / 4 >= widest + 6.dp) 4 else 2
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Profile.entries.chunked(perRow).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
          row.forEach { profile ->
            val active = profile == selected
            val interaction = rememberInteraction()
            val scale by animateFloatAsState(if (active) 1.14f else 1f, Motion.spatial(), label = "profileScale")
            Column(
              Modifier.weight(1f).pressScale(interaction, 0.92f).clip(petal(24.dp, 8.dp))
                .selectable(active, interaction, LocalIndication.current, role = Role.RadioButton) {
                  haptic(HapticFeedbackType.SegmentTick)
                  onSelect(profile)
                }
                .padding(vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Bloom(profile, active, Modifier.size(52.dp).graphicsLayer { scaleX = scale; scaleY = scale })
              Text(
                names.getValue(profile), style = style, maxLines = 1,
                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
              )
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
  Sentence {
    if (state.mode.isRoot) {
      val limited = state.chargeLimit in 1..99
      words(stringResource(if (limited) R.string.home_say_stops else R.string.home_say_charging))
      petal(if (limited) "${state.chargeLimit}%" else stringResource(R.string.home_say_no_limit)) { onOpen(Route.Feature(FeatureCategory.CHARGING.name)) }
    }
    if (warmth != null) {
      words(stringResource(if (state.mode.isRoot) R.string.home_say_and_phone else R.string.home_say_phone))
      petal(stringResource(warmth.label)) { onOpen(Route.Monitor) }
    }
    val free = EngineCommand.Clean(CleanTarget.RAM)
    petal(stringResource(R.string.home_free_memory), busy = state.engine.running == free) { model.run(free) }
  }
}
