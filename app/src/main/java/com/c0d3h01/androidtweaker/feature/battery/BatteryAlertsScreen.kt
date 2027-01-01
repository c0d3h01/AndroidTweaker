package com.c0d3h01.androidtweaker.feature.battery

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.StatusIconStyle
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rememberNotificationPermission
import com.c0d3h01.androidtweaker.ui.components.rows.CellGrid
import com.c0d3h01.androidtweaker.ui.components.rows.PickCell
import com.c0d3h01.androidtweaker.ui.components.rows.Reveal
import com.c0d3h01.androidtweaker.ui.components.rows.SliderRow
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.text.label

@Composable
fun BatteryAlertsScreen(onBack: () -> Unit, model: BatteryViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  BatteryAlertsContent(state.settings, model, onBack)
}

@Composable
fun BatteryAlertsContent(s: BatterySettings, model: BatteryActions, onBack: () -> Unit) {
  val askNotifications = rememberNotificationPermission()
  fun update(change: (BatterySettings) -> BatterySettings) {
    askNotifications()
    model.update(change)
  }

  Page(stringResource(R.string.battery_alerts), onBack = onBack) {
    item(key = "monitor") {
      Section {
        SwitchRow(stringResource(R.string.battery_monitor), s.monitorEnabled, { on -> if (on) askNotifications(); model.setMonitoring(on) }, description = stringResource(R.string.alerts_monitor_desc))
        Reveal(s.monitorEnabled) {
          CellGrid(listOf(R.string.alerts_icon, R.string.alerts_refresh), Modifier.padding(top = 4.dp)) { title, modifier ->
            if (title == R.string.alerts_icon) PickCell(
              stringResource(title), StatusIconStyle.entries.sortedByDescending { it == BatterySettings().icon }, s.icon,
              { stringResource(it.label) }, { v -> update { it.copy(iconStyle = v.code) } }, modifier,
            ) else PickCell(
              stringResource(title), (REFRESH + s.refreshSeconds.coerceIn(15, 60)).distinct().sorted(), s.refreshSeconds.coerceIn(15, 60),
              { stringResource(R.string.live_every, "$it") }, { v -> update { it.copy(refreshSeconds = v) } }, modifier,
            )
          }
        }
      }
    }
    item(key = "alarms") {
      Section(stringResource(R.string.alerts_alarms)) {
        SwitchRow(stringResource(R.string.alert_full_title), s.notifyFull, { v -> update { it.copy(notifyFull = v) } })
        Alarm(R.string.alert_low_title, s.notifyLow, stringResource(R.string.alerts_at, "${s.lowLevel}%"), { v -> update { it.copy(notifyLow = v) } }) {
          SliderRow(stringResource(R.string.alerts_low_at), s.lowLevel, 5..50, { v -> update { it.copy(lowLevel = v) } }, format = { "$it%" })
        }
        Alarm(R.string.alerts_target, s.notifyLevel, stringResource(R.string.alerts_at, "${s.levelAlarm}%"), { v -> update { it.copy(notifyLevel = v) } }) {
          SliderRow(stringResource(R.string.alerts_target_at), s.levelAlarm, 5..100, { v -> update { it.copy(levelAlarm = v) } }, step = 5, format = { "$it%" })
        }
        Alarm(R.string.alert_hot_title, s.notifyHighTemp, "${stringResource(R.string.alerts_above)} ${s.highTempC} °C", { v -> update { it.copy(notifyHighTemp = v) } }) {
          SliderRow(stringResource(R.string.alerts_above), s.highTempC, 35..70, { v -> update { it.copy(highTempC = v) } }, format = { "$it °C" })
        }
        Alarm(R.string.alert_cold_title, s.notifyLowTemp, "${stringResource(R.string.alerts_below)} ${s.lowTempC} °C", { v -> update { it.copy(notifyLowTemp = v) } }) {
          SliderRow(stringResource(R.string.alerts_below), s.lowTempC, -20..20, { v -> update { it.copy(lowTempC = v) } }, format = { "$it °C" })
        }
      }
    }
    item(key = "reports") {
      Section(stringResource(R.string.alerts_reports), foot = stringResource(R.string.alerts_footer)) {
        SwitchRow(stringResource(R.string.report_charged_short), s.chargingSummary, { v -> update { it.copy(chargingSummary = v) } }, description = stringResource(R.string.alerts_charging_desc))
        SwitchRow(stringResource(R.string.report_overnight_title), s.overnightReport, { v -> update { it.copy(overnightReport = v) } }, description = stringResource(R.string.alerts_overnight_desc))
        SwitchRow(stringResource(R.string.report_weekly_title), s.weeklySummary, { v -> update { it.copy(weeklySummary = v) } }, description = stringResource(R.string.alerts_weekly_desc))
        SwitchRow(stringResource(R.string.alert_anomaly_title), s.anomalyAlert, { v -> update { it.copy(anomalyAlert = v) } }, description = stringResource(R.string.alerts_anomaly_desc))
      }
    }
  }
}

private val REFRESH = listOf(15, 30, 45, 60)

/** One alarm. Its [limit] can be changed while it is on, and is said in words while it is not. */
@Composable
private fun Alarm(title: Int, on: Boolean, limit: String, onChange: (Boolean) -> Unit, slider: @Composable () -> Unit) {
  SwitchRow(stringResource(title), on, onChange, description = limit.takeIf { !on })
  Reveal(on) { slider() }
}
