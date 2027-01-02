package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.TabContent
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission

private enum class BatteryTab(val label: Int) { LIVE(R.string.battery_tab_live), HEALTH(R.string.battery_tab_health), USAGE(R.string.battery_tab_usage), HISTORY(R.string.battery_tab_history) }

@Composable
fun BatteryScreen(onOpenAlerts: () -> Unit, showHealth: Boolean = false, model: BatteryViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  BatteryContent(state, onOpenAlerts, model, showHealth)
}

@Composable
fun BatteryContent(state: BatteryUiState, onOpenAlerts: () -> Unit, model: BatteryActions, showHealth: Boolean = false) {
  val askNotifications = rememberNotificationPermission()
  var tab by rememberSaveable(showHealth) { mutableStateOf(if (showHealth) BatteryTab.HEALTH else BatteryTab.LIVE) }
  val exportTitle = stringResource(R.string.battery_export)
  // Also on resume, so granting Usage access in system settings shows results right away.
  LifecycleResumeEffect(tab) {
    if (tab == BatteryTab.USAGE) model.refreshUsage()
    onPauseOrDispose {}
  }
  val more = rememberPicker(listOf(R.string.battery_export_csv, R.string.battery_export_backup), null, { stringResource(it) }) { picked ->
    if (picked == R.string.battery_export_csv) model.exportCsv(exportTitle) else model.exportBackup(exportTitle)
  }

  Page(
    stringResource(R.string.nav_battery),
    actions = {
      RoundButton(Icons.Bell, stringResource(R.string.battery_alerts), onClick = onOpenAlerts)
      RoundButton(Icons.More, stringResource(R.string.battery_more), more.anchor(true)) { more.open = true }
    },
  ) {
    item(key = "tabs") { PageTabs(BatteryTab.entries.map { stringResource(it.label) }, tab.ordinal) { tab = BatteryTab.entries[it] } }
    item(key = "tab") {
      TabContent(tab.ordinal) { shown ->
        when (BatteryTab.entries[shown]) {
          BatteryTab.LIVE -> LivePanel(state, onMonitor = { on ->
            if (on) askNotifications()
            model.setMonitoring(on)
          })
          BatteryTab.HEALTH -> HealthPanel(state)
          BatteryTab.USAGE -> UsagePanel(state, model)
          BatteryTab.HISTORY -> HistoryPanel(state, onDelete = model::deleteHistory)
        }
      }
    }
  }
}
