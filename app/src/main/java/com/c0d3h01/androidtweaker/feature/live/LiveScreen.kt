package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.CheckRow
import com.c0d3h01.androidtweaker.ui.components.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.Note
import com.c0d3h01.androidtweaker.ui.components.Page
import com.c0d3h01.androidtweaker.ui.components.PageTabs
import com.c0d3h01.androidtweaker.ui.components.Section
import com.c0d3h01.androidtweaker.ui.components.SliderRow
import com.c0d3h01.androidtweaker.ui.components.Sub
import com.c0d3h01.androidtweaker.ui.components.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.TabContent
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.text.label
import java.util.Locale

val LiveShape = BloomShape(151.1f, 0.35f, 0.62f, 0.1f)

@Composable
fun LiveScreen(onBack: () -> Unit, model: LiveViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  LifecycleResumeEffect(model) {
    model.refresh()
    onPauseOrDispose {}
  }
  LiveContent(state, model, onBack)
}

/** The overlay and the widgets, with what they will look like at the top. */
@Composable
internal fun LiveContent(state: LiveUiState, model: LiveActions, onBack: () -> Unit) {
  var tab by rememberSaveable { mutableIntStateOf(0) }
  LaunchedEffect(state.editing) { if (state.editing != null) tab = 1 }
  Page(stringResource(R.string.live_title), onBack = onBack, glyph = LiveShape, glyphOn = state.settings.active) {
    item(key = "intro") { Sub(stringResource(R.string.live_intro)) }
    if (state.settings.overlay && !state.mayDraw) item(key = "allow") {
      Note(stringResource(R.string.live_allow), stringResource(R.string.live_allow_body), action = stringResource(R.string.live_allow_action), onAction = model::allow)
    }
    item(key = "tabs") { PageTabs(listOf(stringResource(R.string.live_tab_overlay), stringResource(R.string.live_tab_widgets)), tab) { tab = it } }
    item(key = "content") {
      TabContent(tab) { shown -> if (shown == 0) Overlay(state, model) else Widgets(state, model) }
    }
  }
}

@Composable
private fun Overlay(state: LiveUiState, model: LiveActions) {
  val settings = state.settings
  val look = settings.overlayLook
  val askNotifications = rememberNotificationPermission()
  fun change(to: LiveLook) = model.update { it.copy(overlayLook = to) }
  Column {
    Preview(look, state.samples, fill = false)
    Section {
      SwitchRow(stringResource(R.string.live_show), settings.overlay, { on -> if (on) askNotifications(); model.show(on) }, description = stringResource(R.string.live_show_desc))
      SwitchRow(stringResource(R.string.live_locked), settings.locked, { on -> model.update { it.copy(locked = on) } }, description = stringResource(R.string.live_locked_desc))
    }
    Styles(look, state.samples, ::change)
    Look(look, ::change) {
      SliderRow(stringResource(R.string.live_size), look.size, LiveLook.SIZE, { change(look.copy(size = it)) }, step = 10, format = percent())
    }
    Readings(state, look, ::change)
    Section {
      ChoiceRow(
        stringResource(R.string.live_refresh), LiveSettings.INTERVALS, settings.intervalMs,
        { stringResource(R.string.live_every, if (it % 1000 == 0) "${it / 1000}" else "${it / 1000f}") }, { ms -> model.update { it.copy(intervalMs = ms) } },
      )
      ActionRow(stringResource(R.string.live_reset), icon = Icons.Refresh, enabled = settings.x != LiveSettings.START_X || settings.y != LiveSettings.START_Y) {
        model.update { it.copy(x = LiveSettings.START_X, y = LiveSettings.START_Y) }
      }
    }
  }
}

@Composable
private fun Widgets(state: LiveUiState, model: LiveActions) {
  val settings = state.settings
  val look = state.widgetLook
  // The battery widget is always a flower: only its colors can change.
  val flower = state.placed[state.editing] == false
  val askNotifications = rememberNotificationPermission()
  fun change(to: LiveLook) = model.update { it.withLook(state.editing, to) }
  Column {
    if (!flower) Preview(look, state.samples, fill = true)
    if (state.placed.isNotEmpty()) Section(foot = stringResource(R.string.live_edit_foot)) {
      val names = placedNames(state.placed)
      ChoiceRow(stringResource(R.string.live_edit), listOf(null) + state.placed.keys, state.editing, { names[it] ?: stringResource(R.string.live_edit_new) }, model::edit)
    }
    if (!flower) Presets(look, state.samples, ::change)
    if (state.editing == null) Section(foot = stringResource(if (state.canPin) R.string.live_add_foot else R.string.live_add_by_hand)) {
      if (state.canPin) {
        ActionRow(stringResource(R.string.live_add_live), icon = Icons.Phone) { model.pin(LiveWidget.LIVE) }
        ActionRow(stringResource(R.string.live_add_battery), icon = Icons.Phone) { model.pin(LiveWidget.BATTERY) }
      }
    }
    if (!flower) Styles(look, state.samples, ::change)
    Look(look, ::change, details = !flower) {
      if (look.background != LiveBackground.NONE) SliderRow(stringResource(R.string.live_corners), look.corners, LiveLook.CORNERS, { change(look.copy(corners = it)) }, step = 2)
    }
    if (!flower) Readings(state, look, ::change)
    Section(foot = stringResource(R.string.live_widget_refresh_foot)) {
      ChoiceRow(
        stringResource(R.string.live_refresh), LiveSettings.WIDGET_SECONDS, settings.widgetSeconds,
        { if (it == 0) stringResource(R.string.live_widget_refresh_tap) else pluralStringResource(R.plurals.live_widget_refresh, it, it) },
        { seconds -> if (seconds > 0) askNotifications(); model.update { it.copy(widgetSeconds = seconds) } },
      )
    }
  }
}

@Composable
private fun placedNames(placed: Map<Int, Boolean>): Map<Int?, String> {
  val live = placed.filterValues { it }.keys.withIndex().associate { (i, id) -> id to stringResource(R.string.live_edit_live, i + 1) }
  val battery = placed.filterValues { !it }.keys.withIndex().associate { (i, id) -> id to stringResource(R.string.live_edit_battery, i + 1) }
  return live + battery
}

@Composable
private fun percent(): (Int) -> String {
  val format = stringResource(R.string.live_percent)
  return { String.format(Locale.getDefault(), format, it) }
}

@Composable
private fun Look(look: LiveLook, change: (LiveLook) -> Unit, details: Boolean = true, first: @Composable () -> Unit) = Section(stringResource(R.string.live_look)) {
  first()
  ChoiceRow(stringResource(R.string.live_color), LiveColor.entries, look.color, { stringResource(it.label) }, { change(look.copy(color = it)) })
  if (look.color == LiveColor.OWN) SliderRow(stringResource(R.string.live_hue), look.hue, LiveLook.HUE, { change(look.copy(hue = it)) }, step = 5)
  ChoiceRow(stringResource(R.string.live_background), LiveBackground.entries, look.background, { stringResource(it.label) }, { change(look.copy(background = it)) })
  if (look.background != LiveBackground.NONE) SliderRow(stringResource(R.string.live_opacity), look.opacity, LiveLook.OPACITY, { change(look.copy(opacity = it)) }, step = 5, format = percent())
  if (details) SwitchRow(stringResource(R.string.live_names), look.names, { change(look.copy(names = it)) })
  SwitchRow(stringResource(R.string.live_warn), look.warn, { change(look.copy(warn = it)) }, description = stringResource(R.string.live_warn_desc))
}

/** Every reading with the value that it has now, or why there is none. */
@Composable
private fun Readings(state: LiveUiState, look: LiveLook, change: (LiveLook) -> Unit) = Section(
  stringResource(R.string.live_readings), foot = if (look.style == LiveStyle.CHART) stringResource(R.string.live_readings_chart) else null,
) {
  val now = state.samples.lastOrNull()
  val hz = screenHz()
  Reading.entries.forEach { reading ->
    val value = now?.let { reading.of(it, hz) }
    CheckRow(
      stringResource(reading.label), reading in look.readings, { change(look.with(reading, it)) },
      description = when {
        value != null -> if (value.unit.length > 1) "${value.number} ${value.unit}" else value.number + value.unit
        reading.needsShell && !state.mode.hasShell -> stringResource(R.string.live_needs_shell)
        reading == Reading.FPS -> stringResource(R.string.live_fps_note)
        now == null -> stringResource(R.string.status_reading)
        else -> stringResource(R.string.live_missing)
      },
    )
  }
}
