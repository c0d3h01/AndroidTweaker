package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.CheckCell
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.components.rows.SliderRow
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

/** The color and the ground that the overlay and the widgets share. */
@Composable
internal fun Colors(look: LiveLook, change: (LiveLook) -> Unit) {
  CellGrid(listOf(R.string.live_color, R.string.live_background)) { title, modifier ->
    if (title == R.string.live_color) PickCell(stringResource(title), LiveColor.entries, look.color, { stringResource(it.label) }, { change(look.copy(color = it)) }, modifier)
    else PickCell(stringResource(title), LiveBackground.entries, look.background, { stringResource(it.label) }, { change(look.copy(background = it)) }, modifier)
  }
  Spacer(Modifier.height(6.dp))
  if (look.color == LiveColor.OWN) SliderRow(stringResource(R.string.live_hue), look.hue, LiveLook.HUE, { change(look.copy(hue = it)) }, step = 5)
}

@Composable
internal fun Opacity(look: LiveLook, modifier: Modifier = Modifier, change: (LiveLook) -> Unit) {
  if (look.background != LiveBackground.NONE) SliderRow(stringResource(R.string.live_opacity), look.opacity, LiveLook.OPACITY, { change(look.copy(opacity = it)) }, modifier, step = 5, format = percent())
}

@Composable
internal fun Warn(look: LiveLook, change: (LiveLook) -> Unit) {
  if (look.actions.isEmpty()) SwitchRow(stringResource(R.string.live_warn), look.warn, { change(look.copy(warn = it)) }, description = stringResource(R.string.live_warn_desc))
}

@Composable
internal fun Names(look: LiveLook, change: (LiveLook) -> Unit) = SwitchRow(stringResource(R.string.live_names), look.names, { change(look.copy(names = it)) })

/** Every reading with the value that it has now, or why there is none. */
@Composable
internal fun Readings(state: LiveUiState, look: LiveLook, change: (LiveLook) -> Unit) {
  val showAccess = LocalShowAccess.current
  val hidden = !state.mode.hasShell
  Section(stringResource(R.string.live_readings), action = if (hidden) stringResource(R.string.live_unlock_more) else null, onAction = { showAccess(Need.SHELL) }) {
    val now = state.samples.lastOrNull()
    val hz = screenHz()
    CellGrid(Reading.entries) { reading, modifier ->
      val value = now?.let { reading.of(it, hz) }
      CheckCell(
        stringResource(reading.label), when {
          value != null -> if (value.unit.length > 1) "${value.number} ${value.unit}" else value.number + value.unit
          reading.needsShell && hidden -> stringResource(R.string.needs_access)
          now == null -> stringResource(R.string.status_reading)
          else -> stringResource(R.string.live_missing)
        },
        reading in look.readings, modifier,
      ) { change(look.with(reading, it)) }
    }
  }
}
