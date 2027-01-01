package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.LiveTap
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.TabContent
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.CheckCell
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.components.rows.SliderRow
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun WidgetScreen(onBack: () -> Unit, model: LiveViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  LifecycleResumeEffect(model) {
    model.refresh()
    onPauseOrDispose {}
  }
  WidgetContent(state, model, onBack)
}

/** The usual places of a home screen, in dp. */
private enum class PreviewSize(val label: Int, val width: Int, val height: Int) {
  LARGE(R.string.widget_size_large, 390, 205), MEDIUM(R.string.widget_size_medium, 180, 205), WIDE(R.string.widget_size_wide, 390, 95), SMALL(R.string.widget_size_small, 180, 95),
}

/** One widget: how it looks, and everything that can be changed about it, in three parts. */
@Composable
internal fun WidgetContent(state: LiveUiState, model: LiveActions, onBack: () -> Unit) {
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var size by rememberSaveable { mutableStateOf(PreviewSize.LARGE) }
  val place = state.placed[state.editing]
  val look = state.widgetLook
  fun change(to: LiveLook) = model.update { it.withLook(state.editing, to) }
  Page(
    stringResource(if (place == null) R.string.widget_new else R.string.widget_yours), onBack = onBack,
    dock = if (place == null && state.canPin) ({ PetalButton(stringResource(R.string.widget_add), onClick = model::pin) }) else null,
  ) {
    item(key = "preview") { WidgetPreview(look, state.samples, place?.width ?: size.width, place?.height ?: size.height) }
    item(key = "about") {
      if (place != null) Foot(stringResource(R.string.widget_yours_foot), Modifier.padding(bottom = 6.dp))
      else Column(Modifier.padding(bottom = 6.dp)) {
        Chips(stringResource(R.string.widget_size), PreviewSize.entries, size, { stringResource(it.label) }, { size = it })
        if (!state.canPin) Foot(stringResource(R.string.live_add_by_hand))
      }
    }
    item(key = "tabs") {
      PageTabs(listOf(stringResource(R.string.widget_tab_design), stringResource(R.string.widget_tab_colors), stringResource(R.string.widget_tab_content)), tab) { tab = it }
    }
    item(key = "content") {
      TabContent(tab) { shown ->
        when (shown) {
          0 -> Design(look, state, place != null, ::change)
          1 -> Section {
            Colors(look, ::change)
            Opacity(look, change = ::change)
            Warn(look, ::change)
          }
          else -> Content(look, state, ::change)
        }
      }
    }
  }
}

@Composable
private fun Design(look: LiveLook, state: LiveUiState, placed: Boolean, change: (LiveLook) -> Unit) = Column {
  // One slim line belongs above an app. It leaves a widget empty.
  if (look.actions.isEmpty()) Styles(LiveStyle.entries - LiveStyle.LINE, look, state.samples, change)
  if (look.background != LiveBackground.NONE) Section {
    SliderRow(stringResource(R.string.live_corners), look.corners, LiveLook.CORNERS, { change(look.copy(corners = it)) }, step = 2)
  }
  // A new widget comes from one of these already.
  if (placed) Designs(look, rememberBoards(), remember(state.samples.isEmpty()) { state.samples.takeLast(1) }) { change(it.look) }
}

@Composable
private fun Content(look: LiveLook, state: LiveUiState, change: (LiveLook) -> Unit) = Column {
  if (look.actions.isNotEmpty()) {
    Section(stringResource(R.string.widget_buttons), foot = stringResource(R.string.widget_buttons_foot)) {
      CellGrid(WidgetAction.entries) { action, modifier ->
        CheckCell(
          stringResource(action.label), stringResource(action.command.let { if (it == null) R.string.widget_every_phone else if (it.requiresRoot) R.string.needs_root else R.string.needs_access }),
          action in look.actions, modifier,
        ) { change(look.with(action, it)) }
      }
    }
    Section { Names(look, change) }
    return@Column
  }
  Section {
    CellGrid(listOf(R.string.widget_first, R.string.widget_tap)) { title, modifier ->
      if (title == R.string.widget_first) PickCell(stringResource(title), look.readings, look.readings.first(), { stringResource(it.label) }, { change(look.led(it)) }, modifier)
      else PickCell(stringResource(title), LiveTap.entries, look.tap, { stringResource(it.label) }, { change(look.copy(tap = it)) }, modifier)
    }
    Names(look, change)
  }
  Readings(state, look, change)
}
