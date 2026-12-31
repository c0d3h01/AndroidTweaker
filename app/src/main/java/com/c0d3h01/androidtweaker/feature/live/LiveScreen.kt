package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.ActionRow
import com.c0d3h01.androidtweaker.ui.components.Bloom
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
import com.c0d3h01.androidtweaker.ui.components.pressScale
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rowOut
import com.c0d3h01.androidtweaker.ui.live.LiveBoard
import com.c0d3h01.androidtweaker.ui.live.paint
import com.c0d3h01.androidtweaker.ui.live.short
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.LocalTrait
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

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

/** Finished looks, each drawn as the widget that it makes. */
@Composable
private fun Presets(look: LiveLook, samples: List<LiveSample>, change: (LiveLook) -> Unit) {
  val boards = rememberBoards()
  // One moment is enough: so many pictures don't have to be drawn again every second.
  val shown = remember(samples.isEmpty()) { samples.takeLast(1) }
  var all by rememberSaveable { mutableStateOf(false) }
  Section(
    stringResource(R.string.live_presets), foot = stringResource(R.string.live_presets_foot),
    action = if (all) stringResource(R.string.live_presets_fewer) else stringResource(R.string.live_presets_all, LivePreset.entries.size), onAction = { all = !all },
  ) { PresetGrid(if (all) LivePreset.entries else LivePreset.entries.take(FIRST_PRESETS), look, boards, shown, change) }
}

private const val FIRST_PRESETS = 12

@Composable
private fun PresetGrid(presets: List<LivePreset>, look: LiveLook, boards: Boards, shown: List<LiveSample>, change: (LiveLook) -> Unit) {
  Column(Modifier.rowOut().padding(top = 6.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    presets.chunked(2).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { preset ->
          Tile(stringResource(preset.label), preset.look == look, Modifier.weight(1f), { change(preset.look) }) {
            // Something to see through, as the wallpaper is.
            val behind = if (preset.look.background == LiveBackground.NONE || preset.look.opacity < 100) Color(0xFF5E7C8C) else Color.Transparent
            Canvas(Modifier.fillMaxWidth().height(96.dp).clip(petal(26.dp, 26.dp)).background(behind).border(1.dp, LocalPaint.current.off, petal(26.dp, 26.dp)).clearAndSetSemantics {}) {
              with(boards) { show(preset.look, if (preset.look.style == LiveStyle.CHART) WAVE else shown, fill = true) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun percent(): (Int) -> String {
  val format = stringResource(R.string.live_percent)
  return { String.format(java.util.Locale.getDefault(), format, it) }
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

@Composable
private fun screenHz() = LocalView.current.display?.refreshRate ?: 60f

/** Shows a look before the phone was read, and in the small pictures of the styles. */
private val EXAMPLE = LiveSample(60f, 42f, 2_400_000, 48f, 61f, 680_000_000, 47f, 8_000_000, 3_300_000, 3.4f, 34f, 76, 240_000)

private class Boards(val names: Map<Reading, String>, val measurer: TextMeasurer, val profile: Profile?, val trait: BloomTrait, val night: Boolean, val hz: Float) {
  /** [fill]: as in a widget, which fills its place. */
  fun DrawScope.show(look: LiveLook, samples: List<LiveSample>, fill: Boolean) {
    val cells = look.cells(samples.lastOrNull() ?: EXAMPLE, hz).ifEmpty { look.cells(EXAMPLE, hz) }
    val shares = samples.map { sample -> look.cells(sample, hz).firstOrNull()?.value?.share }
    val history = List((LiveHistory.LENGTH - shares.size).coerceAtLeast(0)) { null } + shares
    val board = LiveBoard(measurer, this, profile, trait, names::getValue)
    val paint = look.paint(profile, night)
    if (fill) return board.fit(size, cells, look, paint, history).draw(this)
    val natural = board.natural(cells, look, paint, history)
    val fits = minOf(1f, size.width / natural.size.width, size.height / natural.size.height)
    translate((size.width - natural.size.width * fits) / 2, (size.height - natural.size.height * fits) / 2) {
      scale(fits, androidx.compose.ui.geometry.Offset.Zero) { natural.draw(this) }
    }
  }
}

@Composable
private fun rememberBoards(): Boards {
  val names = Reading.entries.associateWith { stringResource(it.short) }
  val measurer = rememberTextMeasurer(64)
  val profile = LocalProfile.current
  val trait = LocalTrait.current
  val night = isSystemInDarkTheme()
  val hz = screenHz()
  return remember(names, measurer, profile, trait, night, hz) { Boards(names, measurer, profile, trait, night, hz) }
}

/** The real thing, above the flower of the mode so that its background can be judged. */
@Composable
private fun Preview(look: LiveLook, samples: List<LiveSample>, fill: Boolean) {
  val boards = rememberBoards()
  val shape = LocalProfile.current ?: Profile.BALANCED
  Box(
    Modifier.padding(bottom = 22.dp).fillMaxWidth().height(200.dp).clip(petal(34.dp, 9.dp)).background(LocalPaint.current.tint).clearAndSetSemantics {},
    contentAlignment = Alignment.Center,
  ) {
    Bloom(shape.bloom, LocalPaint.current.mode.fill, Modifier.size(180.dp), count = 100)
    Canvas(Modifier.fillMaxSize().padding(if (fill) 18.dp else 12.dp)) { with(boards) { show(look, samples, fill) } }
  }
}

/** Each style as a small picture of itself. */
@Composable
private fun Styles(look: LiveLook, samples: List<LiveSample>, change: (LiveLook) -> Unit) = Section(stringResource(R.string.live_style)) {
  val boards = rememberBoards()
  Column(Modifier.rowOut().padding(top = 6.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LiveStyle.entries.chunked(3).forEach { row ->
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { style -> StyleTile(style, look, boards, Modifier.weight(1f)) { change(look.copy(style = style)) } }
        repeat(3 - row.size) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun StyleTile(style: LiveStyle, look: LiveLook, boards: Boards, modifier: Modifier, onClick: () -> Unit) {
  val paint = LocalPaint.current
  // Few readings, so that the picture can be read. The page is behind it, so the text takes its colors.
  val small = look.copy(
    style = style, background = if (paint.dark) LiveBackground.DARK else LiveBackground.LIGHT, opacity = 0, names = true,
    readings = when (style) {
      LiveStyle.LINE, LiveStyle.TILES -> listOf(Reading.FPS, Reading.CPU)
      LiveStyle.RINGS -> listOf(Reading.CPU, Reading.GPU)
      LiveStyle.CHART, LiveStyle.BIG, LiveStyle.BLOOM -> listOf(Reading.FPS)
      else -> listOf(Reading.FPS, Reading.CPU, Reading.GPU)
    },
  )
  Tile(stringResource(style.label), style == look.style, modifier, onClick) {
    Canvas(Modifier.fillMaxWidth().height(72.dp).clearAndSetSemantics {}) { with(boards) { show(small, WAVE, fill = true) } }
  }
}

/** One of several pictures to choose from. */
@Composable
private fun Tile(name: String, chosen: Boolean, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  Column(
    modifier.pressScale(interaction, 0.94f).clip(petal(28.dp, 8.dp)).background(if (chosen) paint.tint else Color.Transparent)
      .selectable(chosen, interaction, indication = null, role = Role.RadioButton) {
        haptic(HapticFeedbackType.SegmentTick)
        onClick()
      }.padding(top = 8.dp, bottom = 10.dp, start = 4.dp, end = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    picture()
    Text(name, style = Type.label.copy(fontWeight = if (chosen) FontWeight.ExtraBold else FontWeight.SemiBold), color = if (chosen) paint.mode.text else paint.ink2)
  }
}

private val WAVE = List(LiveHistory.LENGTH) { i -> EXAMPLE.copy(fps = 44 + 16 * kotlin.math.sin(i * 0.55f)) } + EXAMPLE
