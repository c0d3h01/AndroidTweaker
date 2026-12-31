package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.CheckRow
import com.c0d3h01.androidtweaker.ui.components.rows.ChoiceRow
import com.c0d3h01.androidtweaker.ui.components.rows.SliderRow
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

/** The options that the overlay and the widgets share. */
@Composable
internal fun Colors(look: LiveLook, change: (LiveLook) -> Unit) {
  ChoiceRow(stringResource(R.string.live_color), LiveColor.entries, look.color, { stringResource(it.label) }, { change(look.copy(color = it)) })
  if (look.color == LiveColor.OWN) SliderRow(stringResource(R.string.live_hue), look.hue, LiveLook.HUE, { change(look.copy(hue = it)) }, step = 5)
  ChoiceRow(stringResource(R.string.live_background), LiveBackground.entries, look.background, { stringResource(it.label) }, { change(look.copy(background = it)) })
  if (look.background != LiveBackground.NONE) SliderRow(stringResource(R.string.live_opacity), look.opacity, LiveLook.OPACITY, { change(look.copy(opacity = it)) }, step = 5, format = percent())
  if (look.actions.isEmpty()) SwitchRow(stringResource(R.string.live_warn), look.warn, { change(look.copy(warn = it)) }, description = stringResource(R.string.live_warn_desc))
}

@Composable
internal fun Names(look: LiveLook, change: (LiveLook) -> Unit) = SwitchRow(stringResource(R.string.live_names), look.names, { change(look.copy(names = it)) })

/** Every reading with the value that it has now, or why there is none. */
@Composable
internal fun Readings(state: LiveUiState, look: LiveLook, change: (LiveLook) -> Unit) = Section(
  stringResource(R.string.live_readings),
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
