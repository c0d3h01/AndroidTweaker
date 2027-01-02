package com.c0d3h01.androidtweaker.feature.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveSettings
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.Note
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.TabContent
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.SliderRow
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import java.util.Locale

val LiveShape = BloomShape(151.1f, 0.35f, 0.62f, 0.1f)

@Composable
fun LiveScreen(onBack: () -> Unit, onWidget: () -> Unit, widgets: Boolean = false, model: LiveViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  LifecycleResumeEffect(model) {
    model.refresh()
    onPauseOrDispose {}
  }
  LiveContent(state, model, onBack, onWidget, widgets)
}

/** The overlay and the widgets, with what they will look like at the top. */
@Composable
internal fun LiveContent(state: LiveUiState, model: LiveActions, onBack: () -> Unit, onWidget: () -> Unit, widgets: Boolean = false) {
  var tab by rememberSaveable { mutableIntStateOf(0) }
  Page(stringResource(if (widgets) R.string.live_tab_widgets else R.string.live_title), onBack = onBack) {
    if (state.settings.overlay && !state.mayDraw) item(key = "allow") {
      Note(stringResource(R.string.live_allow), stringResource(R.string.live_allow_body), action = stringResource(R.string.live_allow_action), onAction = model::allow)
    }
    if (widgets) {
      item(key = "widgets") { Widgets(state, model, onWidget) }
      return@Page
    }
    item(key = "tabs") { PageTabs(listOf(stringResource(R.string.live_tab_overlay), stringResource(R.string.live_tab_widgets)), tab) { tab = it } }
    item(key = "content") {
      TabContent(tab) { shown -> if (shown == 0) Overlay(state, model) else Widgets(state, model, onWidget) }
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
    Preview(look, state.samples)
    Section {
      SwitchRow(stringResource(R.string.live_show), settings.overlay, { on -> if (on) askNotifications(); model.show(on) }, description = stringResource(R.string.live_show_desc))
      SwitchRow(stringResource(R.string.live_locked), settings.locked, { on -> model.update { it.copy(locked = on) } }, description = stringResource(R.string.live_locked_desc))
    }
    Styles(LiveStyle.entries, look, state.samples, ::change)
    Section { Colors(look, ::change) }
    Section {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SliderRow(stringResource(R.string.live_size), look.size, LiveLook.SIZE, { change(look.copy(size = it)) }, Modifier.weight(1f), step = 10, format = percent())
        Opacity(look, Modifier.weight(1f), R.string.live_background, ::change)
      }
    }
    Readings(state, look, ::change)
    Section {
      Names(look, ::change)
      Warn(look, ::change)
    }
    Section(stringResource(R.string.live_refresh)) {
      Chips(
        stringResource(R.string.live_refresh), LiveSettings.INTERVALS, settings.intervalMs,
        { stringResource(R.string.live_every, if (it % 1000 == 0) "${it / 1000}" else "${it / 1000f}") }, { ms -> model.update { it.copy(intervalMs = ms) } },
      )
    }
    Section {
      ActionRow(stringResource(R.string.live_reset)) { model.update { it.copy(x = LiveSettings.START_X, y = LiveSettings.START_Y) } }
    }
  }
}

@Composable
internal fun percent(): (Int) -> String {
  val format = stringResource(R.string.live_percent)
  return { String.format(Locale.getDefault(), format, it) }
}
