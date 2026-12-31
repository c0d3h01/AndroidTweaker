package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LivePreset
import com.c0d3h01.androidtweaker.domain.live.LiveSample
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.WidgetGroup
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.ChoiceRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.short

/** The widgets that are there, and the designs for a new one. */
@Composable
internal fun Widgets(state: LiveUiState, model: LiveActions, onWidget: () -> Unit) {
  val askNotifications = rememberNotificationPermission()
  val boards = rememberBoards()
  // One moment is enough: so many pictures don't have to be drawn again every second.
  val shown = remember(state.samples.isEmpty()) { state.samples.takeLast(1) }
  fun open(widget: Int?) {
    model.edit(widget)
    onWidget()
  }
  Column {
    if (state.placed.isNotEmpty()) Section(stringResource(R.string.widget_placed), foot = stringResource(R.string.widget_placed_foot)) {
      TileRows(state.placed.entries.toList(), 2) { (id, place), modifier ->
        val look = state.settings.lookOf(id)
        WidgetTile(stringResource(if (look.actions.isEmpty()) look.style.label else look.actions.singleOrNull()?.short ?: R.string.widget_buttons), look, place.width, place.height, boards, shown, modifier) { open(id) }
      }
    }
    Designs(null, boards, shown) { preset ->
      model.update { it.withLook(null, preset.look) }
      open(null)
    }
    Section(foot = stringResource(R.string.live_widget_refresh_foot)) {
      ChoiceRow(
        stringResource(R.string.live_refresh), LiveSettings.WIDGET_SECONDS, state.settings.widgetSeconds,
        { if (it == 0) stringResource(R.string.live_widget_refresh_tap) else pluralStringResource(R.plurals.live_widget_refresh, it, it) },
        { seconds -> if (seconds > 0) askNotifications(); model.update { it.copy(widgetSeconds = seconds) } },
      )
    }
  }
}

/** The finished designs, a section for each group. */
@Composable
internal fun Designs(chosen: LiveLook?, boards: Boards, samples: List<LiveSample>, onPick: (LivePreset) -> Unit) = WidgetGroup.entries.forEach { group ->
  Section(stringResource(group.label)) {
    TileRows(LivePreset.entries.filter { it.group == group }, 3) { preset, modifier ->
      WidgetTile(stringResource(preset.label), preset.look, 180, 160, boards, samples, modifier, chosen = preset.look == chosen) { onPick(preset) }
    }
  }
}
