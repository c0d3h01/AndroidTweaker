package com.c0d3h01.androidtweaker.feature.tune

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.Route
import com.c0d3h01.androidtweaker.app.route
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.feature.AlertsShape
import com.c0d3h01.androidtweaker.feature.WidgetsShape
import com.c0d3h01.androidtweaker.feature.live.LiveShape
import com.c0d3h01.androidtweaker.feature.scripts.ScriptsShape
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.Cell
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid

@Composable
fun TuneScreen(onOpen: (Route) -> Unit, model: TuneViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  LifecycleResumeEffect(model) {
    model.refreshWidgets()
    onPauseOrDispose {}
  }
  TuneContent(state, onOpen)
}

/** One page. [what] says what it is for, for as long as the phone can't use it. */
private class Plot(val title: Int, val state: String, val on: Boolean, val shape: BloomShape, val route: Route?, val need: Need?, val what: Int = 0)

/** Every tweak as a small tile. What this phone can use comes first, and the rest says what it needs. */
@Composable
fun TuneContent(state: TuneUiState, onOpen: (Route) -> Unit) {
  val resources = LocalResources.current
  val showAccess = LocalShowAccess.current
  fun onOff(on: Boolean) = resources.getString(if (on) R.string.on else R.string.off)
  fun page(category: FeatureCategory, what: Int) =
    Plot(category.label, category.summary(state.features, resources), category.isOn(state.features), category.shape, Route.Feature(category.name), category.need, what)
  val charging = page(FeatureCategory.CHARGING, R.string.what_charging)
  val automatic = Plot(R.string.auto_enable, onOff(state.auto.enabled), state.auto.enabled, SmartShape, Route.Smart, Need.ROOT, R.string.what_automatic)
  val heat = page(FeatureCategory.HEAT, R.string.what_heat)
  val standby = page(FeatureCategory.STANDBY, R.string.what_standby)
  val display = page(FeatureCategory.DISPLAY, R.string.what_display)
  val network = page(FeatureCategory.NETWORK, R.string.what_network)
  val apps = listOf(FeatureCategory.APP_MODES to R.string.what_app_modes, FeatureCategory.REMOVE_APPS to R.string.what_remove_apps)
    .filter { (category, _) -> category.visible(state.features) }.map { (category, what) -> page(category, what) }
  val cleanUp = page(FeatureCategory.MAINTENANCE, R.string.what_clean_up)
  val advanced = Plot(R.string.tune_advanced, resources.getString(R.string.sum_advanced), false, AdvancedShape, Route.Advanced, Need.ROOT, R.string.what_advanced)
  val live = Plot(R.string.live_title, if (state.overlay) onOff(true) else resources.getString(if (state.mode.hasShell) R.string.live_plot else R.string.live_plot_open), state.overlay, LiveShape, Route.Live(), null)
  val widgets = Plot(R.string.live_tab_widgets, resources.getString(R.string.live_placed, state.widgets), state.widgets > 0, WidgetsShape, Route.Live(widgets = true), null)
  val alerts = Plot(R.string.battery_alerts, onOff(state.alerts.monitorEnabled), state.alerts.monitorEnabled, AlertsShape, Route.BatteryAlerts, null)
  // Reading and writing scripts needs no shell.
  val scripts = Plot(
    R.string.scripts_title, if (state.scripts == 0) resources.getString(R.string.scripts_read_and_edit) else resources.getQuantityString(R.plurals.scripts_yours, state.scripts, state.scripts),
    state.scripts > 0, ScriptsShape, Route.Scripts, null,
  )
  val groups: List<Triple<Int, Need?, List<Plot>>> = if (state.mode.isRoot) listOf(
    Triple(R.string.tune_group_power, null, listOf(charging, automatic, heat, standby)),
    Triple(R.string.tune_group_phone, null, listOf(display, network) + apps),
    Triple(R.string.tune_group_tools, null, listOf(cleanUp, live, widgets, scripts, alerts, advanced)),
  ) else {
    // The modes have no page of their own: they are on Home once there is root.
    val modes = Plot(R.string.widget_modes_name, "", false, ModesShape, null, Need.ROOT, R.string.what_modes)
    val rooted = listOf(modes, charging, automatic, heat, advanced)
    val shell = listOf(display, standby, network) + apps + cleanUp
    val open = listOf(live, widgets, alerts, scripts)
    if (state.mode.hasShell) listOf(Triple(R.string.tune_group_ready, null, shell + open), Triple(R.string.tune_group_root, Need.ROOT, rooted))
    else listOf(Triple(R.string.tune_group_ready, null, open), Triple(R.string.tune_group_shell, Need.SHELL, shell), Triple(R.string.tune_group_root, Need.ROOT, rooted))
  }
  Page(stringResource(R.string.nav_tune)) {
    groups.forEach { (title, need, plots) ->
      item(key = title) {
        Section(stringResource(title), action = need?.let { stringResource(R.string.tune_unlock) }, onAction = { showAccess(need) }) {
          CellGrid(plots, fill = false) { plot, modifier ->
            val usable = plot.need?.unmet(state.mode) == null
            Cell(stringResource(plot.title), if (usable) plot.state else stringResource(plot.what), plot.shape, plot.on && usable, modifier) {
              if (plot.route == null) showAccess(plot.need) else onOpen(plot.route)
            }
          }
        }
      }
    }
  }
}
