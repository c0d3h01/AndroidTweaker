package com.c0d3h01.androidtweaker.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.app.route
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.device.formatKHz
import com.c0d3h01.androidtweaker.domain.engine.CleanTarget
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.AutoReason
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.feature.AlertsShape
import com.c0d3h01.androidtweaker.feature.HealthShape
import com.c0d3h01.androidtweaker.feature.WidgetsShape
import com.c0d3h01.androidtweaker.feature.battery.DayChart
import com.c0d3h01.androidtweaker.feature.live.LiveShape
import com.c0d3h01.androidtweaker.feature.tune.pages.LimitWord
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.controls.justDone
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.flower.Bloom
import com.c0d3h01.androidtweaker.ui.components.page.Hero
import com.c0d3h01.androidtweaker.ui.components.page.PAGE_END
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Percent
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.Cell
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SentenceScope
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.text.description
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.roundToInt

@Composable
fun HomeScreen(onOpen: (Route) -> Unit, model: HomeViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  LifecycleResumeEffect(model) {
    model.refresh()
    onPauseOrDispose {}
  }
  HomeContent(state, onOpen, model)
}

/** The battery, what this phone lets the user change, and how the phone is doing. Nothing here asks for access. */
@Composable
fun HomeContent(state: HomeUiState, onOpen: (Route) -> Unit, model: HomeActions) {
  val shown = state.engine.pendingProfile ?: state.runningProfile
  Page(stringResource(R.string.nav_home), plain = true) {
    state.update?.let { info ->
      item(key = "update") {
        Note(stringResource(R.string.home_update_title, info.version.toString()), null, icon = Icons.Down, action = stringResource(R.string.home_update_action)) { onOpen(Route.Settings) }
      }
    }
    item(key = "battery") {
      val reading = state.reading
      Hero({
        BatteryFlower(
          reading?.level, shown, it, charging = reading?.isCharging == true,
          chargeLimit = if (state.mode.isRoot) state.chargeLimit else 0, onSelect = if (state.mode.isRoot) model::apply else null,
        )
      }) { Percent(reading?.level, estimate(state), status(state)) { onOpen(Route.Battery()) } }
    }
    if (state.mode.isRoot) item(key = "modes") { Modes(state, shown, model) }
    else if (state.mode.hasShell) item(key = "actions") {
      Sentence(gap = 12.dp) {
        Command(EngineCommand.BackgroundKill, R.string.widget_action_apps, state, model)
        Command(EngineCommand.DozeNow, R.string.home_doze_now, state, model)
      }
    }
    item(key = "readings") { Readings(state) }
    item(key = "day") { DayChart(state.samples, heat = false) }
    item(key = "pages") { Shortcuts(state, onOpen) }
  }
}

@Composable
private fun estimate(state: HomeUiState): String {
  val reading = state.reading
  return when {
    reading == null -> stringResource(R.string.status_reading)
    reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
    state.estimateMs == null -> stringResource(R.string.home_estimate_pending)
    reading.isCharging -> stringResource(R.string.time_to_full, formatDuration(state.estimateMs))
    else -> stringResource(R.string.time_left, formatDuration(state.estimateMs))
  }
}

/** Such as "On battery, cool". */
@Composable
private fun status(state: HomeUiState): String? = state.reading?.let { reading ->
  listOfNotNull(stringResource(reading.statusLabel), state.warmth?.let { stringResource(it.label) }).joinToString(", ")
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

/** The mode that runs, all four to choose from, and what people with root change most. */
@Composable
private fun Modes(state: HomeUiState, shown: Profile?, model: HomeActions) = Column(Modifier.padding(bottom = 12.dp)) {
  FlowRow(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(shown?.label ?: R.string.home_no_profile), style = Type.name, color = LocalPaint.current.mode.text)
    Text(profileNote(state, shown), style = Type.value, color = LocalPaint.current.ink2)
  }
  ProfileFlowers(shown, model::apply)
  Sentence(gap = 0.dp) {
    words(stringResource(R.string.say_stop_charging))
    LimitWord(state.chargeLimit, !state.engine.busy, model::setChargeLimit)
    Command(EngineCommand.Clean(CleanTarget.RAM), R.string.clean_ram, state, model)
  }
}

@Composable
private fun SentenceScope.Command(command: EngineCommand, label: Int, state: HomeUiState, model: HomeActions) =
  petal(stringResource(label), busy = state.engine.running == command, done = state.engine.justDone(command)) { model.run(command) }

/** Every profile as its own small pattern. Two to a row where the names need it. */
@Composable
private fun ProfileFlowers(selected: Profile?, onSelect: (Profile) -> Unit) {
  val haptic = rememberHaptic()
  val paint = LocalPaint.current
  val measurer = rememberTextMeasurer()
  val names = Profile.entries.associateWith { stringResource(it.label) }
  val widest = with(LocalDensity.current) { names.values.maxOf { measurer.measure(it, Type.tab, softWrap = false).size.width }.toDp() }
  BoxWithConstraints(Modifier.rowOut().fillMaxWidth().padding(vertical = 2.dp)) {
    val perRow = listOf(4, 2).firstOrNull { maxWidth / it >= widest + 2.dp } ?: 1
    Column(Modifier.selectableGroup()) {
      Profile.entries.chunked(perRow).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
          row.forEach { profile ->
            val active = profile == selected
            val interaction = rememberInteraction()
            val scale by animateFloatAsState(if (active) 1.1f else 1f, motionOrSnap(Motion.pop(500)), label = "profileScale")
            val color by animateColorAsState(if (active) paint.ink else paint.ink2, Motion.fade(300), label = "profileName")
            Column(
              Modifier.weight(1f).pressScale(interaction, 0.92f)
                .selectable(active, interaction, indication = null, role = Role.RadioButton) {
                  haptic(HapticFeedbackType.SegmentTick)
                  onSelect(profile)
                }
                .padding(vertical = 5.dp),
              horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Bloom(profile.bloom, paint.of(profile).fill.takeIf { active }, Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale })
              Text(names.getValue(profile), style = Type.tab, color = color, maxLines = 1)
            }
          }
        }
      }
    }
  }
}

/** Six numbers that every phone gives an app. */
@Composable
private fun Readings(state: HomeUiState) = Section {
  val reading = state.reading
  val snap = state.snapshot
  val paint = LocalPaint.current
  StatGrid(
    listOf(
      Stat(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW)),
      Stat(stringResource(R.string.home_battery_heat), formatTemp(reading?.tempC), color = paint.bad.takeIf { (reading?.tempC ?: 0f) >= 42f }),
      Stat(stringResource(R.string.device_memory), share(snap?.memory?.usedFraction)),
      // Android hides the usage from apps on most phones, but not the speed.
      if (state.cpuUse != null) Stat(stringResource(R.string.live_reading_cpu), share(state.cpuUse / 100))
      else Stat(stringResource(R.string.live_reading_cpu_clock), formatKHz(snap?.cpu?.peakKHz)),
      Stat(stringResource(R.string.device_storage), share(snap?.storage?.usedFraction)),
      Stat(stringResource(R.string.device_network), state.network?.let { stringResource(R.string.home_per_second, formatBytes(it)) } ?: "—"),
    ),
  )
}

private fun share(fraction: Float?) = fraction?.let { "${(it * 100).roundToInt()}\u00A0%" } ?: "—"

private class Shortcut(val title: Int, val state: String, val on: Boolean, val shape: BloomShape, val route: Route)

/** What works on every phone, one tap away. */
@Composable
private fun Shortcuts(state: HomeUiState, onOpen: (Route) -> Unit) {
  val alarms = state.battery.alarms
  val pages = listOf(
    Shortcut(R.string.live_tile, stringResource(if (state.overlay) R.string.on else R.string.off), state.overlay, LiveShape, Route.Live()),
    Shortcut(R.string.live_tab_widgets, stringResource(R.string.home_widgets, state.widgets), state.widgets > 0, WidgetsShape, Route.Live(widgets = true)),
    Shortcut(R.string.home_battery_health, state.health?.let { "$it%" } ?: stringResource(R.string.home_learning), state.health != null, HealthShape, Route.Battery(showHealth = true)),
    Shortcut(
      R.string.battery_alerts, stringResource(if (state.battery.monitorEnabled) R.string.sum_on else R.string.home_alerts_ready, alarms),
      state.battery.monitorEnabled, AlertsShape, Route.BatteryAlerts,
    ),
  )
  CellGrid(pages, Modifier.padding(bottom = PAGE_END)) { page, modifier -> Cell(stringResource(page.title), page.state, page.shape, page.on, modifier) { onOpen(page.route) } }
}
