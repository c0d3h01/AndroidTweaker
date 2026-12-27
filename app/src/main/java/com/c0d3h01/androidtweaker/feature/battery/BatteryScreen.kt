package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.ui.components.PageTabs
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals

private enum class BatteryTab(val label: Int) { LIVE(R.string.battery_tab_live), HEALTH(R.string.battery_tab_health), USAGE(R.string.battery_tab_usage), HISTORY(R.string.battery_tab_history) }

@Composable
fun BatteryScreen(onOpenAlerts: () -> Unit, showUsage: Boolean = false, model: BatteryViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  BatteryContent(state, onOpenAlerts, model, showUsage)
}

@Composable
fun BatteryContent(state: BatteryUiState, onOpenAlerts: () -> Unit, model: BatteryActions, showUsage: Boolean = false) {
  val askNotifications = rememberNotificationPermission()
  var tab by rememberSaveable(showUsage) { mutableStateOf(if (showUsage) BatteryTab.USAGE else BatteryTab.LIVE) }
  var menu by remember { mutableStateOf(false) }
  val exportTitle = stringResource(R.string.battery_export)
  // Also on resume, so granting Usage access in system settings shows results right away.
  LifecycleResumeEffect(tab) {
    if (tab == BatteryTab.USAGE) model.refreshUsage()
    onPauseOrDispose {}
  }

  val lists = BatteryTab.entries.map { rememberLazyListState() }
  ScreenScaffold(
    title = stringResource(R.string.nav_battery),
    actions = {
      IconButton(onClick = onOpenAlerts) { Icon(Icons.Outlined.Notifications, stringResource(R.string.battery_alerts)) }
      Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.battery_more)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
          DropdownMenuItem(text = { Text(stringResource(R.string.battery_export_csv)) }, onClick = { menu = false; model.exportCsv(exportTitle) })
          DropdownMenuItem(text = { Text(stringResource(R.string.battery_export_backup)) }, onClick = { menu = false; model.exportBackup(exportTitle) })
        }
      }
    },
    tabs = { PageTabs(BatteryTab.entries.map { stringResource(it.label) }, tab.ordinal) { tab = BatteryTab.entries[it] } },
    listState = lists[tab.ordinal],
  ) {
    item(key = tab.name) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (tab) {
          BatteryTab.LIVE -> LivePanel(state, onMonitor = { on ->
            if (on) askNotifications()
            model.setMonitoring(on)
          })
          BatteryTab.HEALTH -> HealthPanel(state)
          BatteryTab.USAGE -> UsagePanel(state, onGrant = model::openUsageAccess, onAppInfo = model::openAppInfo)
          BatteryTab.HISTORY -> HistoryPanel(state, onDelete = model::deleteHistory)
        }
      }
    }
  }
}

/** Low levels warn; everything else is the accent of the app. */
@Composable
internal fun levelColor(level: Int?): Color = when {
  level == null -> MaterialTheme.colorScheme.outline
  level <= 15 -> LocalSignals.current.bad
  level <= 30 -> LocalSignals.current.warn
  else -> MaterialTheme.colorScheme.primary
}
