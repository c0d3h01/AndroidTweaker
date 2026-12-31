package com.c0d3h01.androidtweaker.feature.battery

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.analysis.qualityTier
import com.c0d3h01.androidtweaker.domain.battery.chargeSpeed
import com.c0d3h01.androidtweaker.domain.battery.formatCurrent
import com.c0d3h01.androidtweaker.domain.battery.formatDuration
import com.c0d3h01.androidtweaker.domain.battery.formatMah
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.battery.formatVoltage
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.charts.LegendRow
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.charts.SeedStrip
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.PetalButton
import com.c0d3h01.androidtweaker.ui.components.controls.Weight
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.flower.BatteryFlower
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.LevelHeader
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.AppIcon
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.rows.NavRow
import com.c0d3h01.androidtweaker.ui.components.rows.Sentence
import com.c0d3h01.androidtweaker.ui.components.rows.SwitchRow
import com.c0d3h01.androidtweaker.ui.components.rows.rowOut
import com.c0d3h01.androidtweaker.ui.components.sheets.Ask
import com.c0d3h01.androidtweaker.ui.components.sheets.Lead
import com.c0d3h01.androidtweaker.ui.components.sheets.Sheet
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.text.statusLabel
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalProfile
import com.c0d3h01.androidtweaker.ui.theme.Type
import java.util.Locale

private const val COLUMNS = 16

private fun rate(value: Float?, rough: Boolean) = value?.let { String.format(Locale.US, "%s%.1f\u00A0%%/h", if (rough) "≈" else "", it) } ?: "—"

@Composable
internal fun LivePanel(state: BatteryUiState, onMonitor: (Boolean) -> Unit) {
  val reading = state.reading
  LevelHeader(reading?.level, liveEstimate(state) ?: stringResource(R.string.status_reading), reading?.let { liveStatus(it) }, Modifier.padding(bottom = 22.dp))
  DayCharts(state.samples)
  val rough = state.drainOnRough || state.drainOffRough
  Section(stringResource(R.string.battery_now), foot = if (rough) stringResource(R.string.battery_drain_rough) else null) {
    StatGrid(
      listOf(
        Stat(stringResource(if (reading?.isCharging == true) R.string.battery_power_in else R.string.battery_power_out), formatPower(reading?.powerW)),
        Stat(stringResource(R.string.battery_current), formatCurrent(reading?.currentMa)),
        Stat(stringResource(R.string.battery_temperature), formatTemp(reading?.tempC), color = LocalPaint.current.bad.takeIf { (reading?.tempC ?: 0f) >= 42f }),
        Stat(stringResource(R.string.battery_voltage), formatVoltage(reading?.voltageMv)),
        Stat(stringResource(R.string.battery_drain_screen_on), rate(state.drainOn, state.drainOnRough)),
        Stat(stringResource(R.string.battery_drain_screen_off), rate(state.drainOff, state.drainOffRough)),
      ),
      columns = 2,
    )
  }
  Section(foot = if (state.samples.size < 2) stringResource(R.string.battery_chart_empty_body) else null) {
    SwitchRow(
      stringResource(R.string.battery_monitor), state.settings.monitorEnabled, onMonitor,
      description = stringResource(
        when {
          !state.settings.monitorEnabled -> R.string.battery_monitor_off
          state.monitor == MonitorStatus.RUNNING -> R.string.battery_monitor_running
          state.monitor == MonitorStatus.STARTING -> R.string.monitor_chip_starting
          else -> R.string.battery_monitor_unavailable
        },
      ),
    )
  }
}

/** The recorded level and temperature, in as many columns as a finger can tell apart. */
@Composable
private fun DayCharts(samples: List<BatterySample>) {
  if (samples.size < 2) return
  val context = LocalContext.current
  val slots = remember(samples) { slots(samples) }
  val ends = TimeText.clock(context, samples.first().at) to stringResource(R.string.auto_status_title)
  Section(stringResource(R.string.battery_day), foot = stringResource(R.string.battery_day_note)) {
    Pad {
      SeedChart(       slots.map { slot -> ChartColumn(slot?.let { it.level / 100f }, slot?.let { "${it.level}%, ${TimeText.clock(context, it.at)}" } ?: "—", bright = slot?.charging == true) },
        ends = ends,
      )
    }
  }
  val temps = slots.mapNotNull { it?.tempC }
  if (temps.size < 2) return
  // The span of a normal day, so that a tenth of a degree doesn't look like heat.
  val low = minOf(29f, temps.min())
  val high = maxOf(39f, temps.max())
  Section(stringResource(R.string.battery_temperature), foot = stringResource(R.string.battery_warmth_note)) {
    Pad {
      SeedChart(
        slots.map { slot ->
          val celsius = slot?.tempC
          ChartColumn(celsius?.let { (it - low) / (high - low) }, if (celsius == null) "—" else "${formatTemp(celsius)}, ${TimeText.clock(context, slot.at)}", bright = (celsius ?: 0f) > 36f)
        },
        rows = 1, ends = ends,
      )
    }
  }
}

/** The last sample in each of [COLUMNS] equal parts of the time. Null where the monitor was off. */
private fun slots(samples: List<BatterySample>): List<BatterySample?> {
  val start = samples.first().at
  val span = (samples.last().at - start).coerceAtLeast(1)
  val slots = arrayOfNulls<BatterySample>(COLUMNS)
  samples.forEach { slots[((it.at - start) * COLUMNS / span).toInt().coerceAtMost(COLUMNS - 1)] = it }
  return slots.asList()
}

/** Such as "Charging, AC charger, fast". */
@Composable
private fun liveStatus(reading: BatteryReading): String = listOfNotNull(
  stringResource(reading.statusLabel),
  if (reading.isPlugged) stringResource(reading.plugged.label) else null,
  if (reading.isCharging) stringResource(chargeSpeed(reading.currentMa, reading.powerW, reading.plugged).label).lowercase() else null,
).joinToString(", ")

@Composable
private fun liveEstimate(state: BatteryUiState): String? {
  val reading = state.reading ?: return null
  return when {
    reading.isCharging && (reading.level ?: 0) >= 100 -> stringResource(R.string.battery_topped_up)
    reading.isCharging -> state.toFullMs?.let { stringResource(R.string.time_to_full, formatDuration(it)) } ?: stringResource(R.string.measuring_charge)
    reading.isPlugged -> stringResource(R.string.plugged_not_charging)
    else -> state.remainingMs?.let { stringResource(R.string.time_left, formatDuration(it)) } ?: stringResource(R.string.measuring_drain)
  }
}

@Composable
private fun Flower(level: Int?, profile: Profile?, colors: ((Int) -> Color)? = null) =
  Box(Modifier.fillMaxWidth().padding(bottom = 22.dp), contentAlignment = Alignment.Center) {
    BatteryFlower(level, profile, Modifier.widthIn(max = 330.dp), colors = colors)
  }

@Composable
internal fun HealthPanel(state: BatteryUiState) {
  val health = state.health
  val percent = health?.percent?.coerceIn(0, 100)
  Flower(percent ?: 0, LocalProfile.current)
  Sentence(gap = 6.dp) { words(if (percent == null) stringResource(R.string.battery_seeds_unknown) else stringResource(R.string.battery_seeds_good, percent)) }
  val design = health?.designMah
  if (percent != null && design != null) {
    Foot(stringResource(R.string.battery_seeds_note, formatMah(Math.round(design / 100f)), 100 - percent, stringResource(health.grade.label)), Modifier.padding(bottom = 26.dp))
  }
  Section {
    InfoRow(stringResource(R.string.battery_capacity_now), formatMah(health?.capacityMah))
    InfoRow(stringResource(R.string.battery_capacity_design), formatMah(health?.designMah))
    InfoRow(stringResource(R.string.battery_cycles), health?.cycles?.toString() ?: "—")
  }
  val charges = state.sessions.filter { it.charging && it.quality > 0 }.takeLast(10)
  if (charges.isNotEmpty()) {
    Section(stringResource(R.string.battery_charge_quality), foot = stringResource(R.string.battery_quality_note)) {
      Pad {
        charges.reversed().forEach { s ->
          MeterRow(
            stringResource(R.string.battery_level_range, s.startLevel, s.endLevel), s.quality / 100f, "${s.quality}",
            color = if (s.quality < 80) LocalPaint.current.heart else LocalPaint.current.mode.fill, labelWidth = 92.dp,
          )
        }
      }
    }
  }
}

@Composable
internal fun UsagePanel(state: BatteryUiState, model: BatteryActions) {
  val paint = LocalPaint.current
  val screen = state.screen
  val total = screen?.let { it.screenOnMs + it.screenOffMs } ?: 0L
  if (screen == null || total == 0L) {
    Flower(0, Profile.BATTERY)
    Section(stringResource(R.string.battery_screen_week), foot = stringResource(R.string.battery_screen_empty)) {}
  } else {
    val on = screen.screenOnMs * 100f / total
    val awake = on + screen.awakeMs * 100f / total
    Flower(100, Profile.BATTERY) { seed -> if (seed < on) paint.balanced.fill else if (seed < awake) paint.heart else paint.battery.fill }
    Section(stringResource(R.string.battery_screen_week)) {
      Pad {
        LegendRow(paint.balanced.fill, stringResource(R.string.battery_screen_on), formatDuration(screen.screenOnMs))
        LegendRow(paint.heart, stringResource(R.string.battery_awake), formatDuration(screen.awakeMs))
        LegendRow(paint.battery.fill, stringResource(R.string.battery_deep_sleep), formatDuration(screen.deepSleepMs))
      }
    }
  }
  Section(stringResource(R.string.battery_apps_since_charge), foot = if (state.usageAccess && state.apps.isEmpty()) stringResource(R.string.battery_apps_empty) else null) {
    if (!state.usageAccess) {
      ActionRow(stringResource(R.string.battery_usage_access), description = stringResource(R.string.battery_usage_access_body), onClick = model::openUsageAccess)
      // Since Android 13, sensitive settings can be locked for apps installed from a file.
      if (Build.VERSION.SDK_INT >= 33) {
        NavRow(stringResource(R.string.battery_usage_restricted), description = stringResource(R.string.battery_usage_restricted_body), onClick = model::openAppInfo)
      }
    } else state.apps.forEach { app ->
      Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        AppIcon(app.packageName, app.label, model::icon)
        Column(Modifier.weight(1f)) {
          Text(app.label, Modifier.padding(bottom = 6.dp), style = Type.row, maxLines = 1, overflow = TextOverflow.Ellipsis)
          DotMeter(app.share)
        }
        Text(formatDuration(app.screenMs), style = Type.body, color = paint.ink2)
      }
    }
  }
}

@Composable
internal fun HistoryPanel(state: BatteryUiState, onDelete: () -> Unit) {
  var confirm by remember { mutableStateOf(false) }
  if (state.sessions.isEmpty()) {
    EmptyState(Icons.Clock, stringResource(R.string.battery_history_empty), stringResource(R.string.battery_history_empty_body))
  } else {
    Section(foot = stringResource(R.string.battery_history_note)) {
      state.sessions.takeLast(40).reversed().forEach { session ->
        // Without the key, the open sheet would change when a new session arrives.
        key(session.start) { SessionRow(session) }
      }
    }
    Section { ActionRow(stringResource(R.string.battery_delete_history), danger = true) { confirm = true } }
  }
  if (confirm) Ask(stringResource(R.string.battery_delete_history_ask), stringResource(R.string.battery_delete_history_body), { confirm = false }) { close ->
    PetalButton(stringResource(R.string.battery_delete_history_do), weight = Weight.SOLID_DANGER, height = 50.dp) { close(onDelete) }
    PetalButton(stringResource(R.string.action_cancel), weight = Weight.QUIET, height = 50.dp) { close {} }
  }
}

@Composable
private fun SessionRow(session: BatterySession) {
  var open by rememberSaveable { mutableStateOf(false) }
  val title = stringResource(if (session.charging) R.string.battery_session_charge else R.string.battery_session_discharge, session.startLevel, session.endLevel)
  val time = "${TimeText.dayClock(LocalContext.current, session.start)}, ${formatDuration(session.durationMs)}"
  Column(Modifier.rowOut().press(RoundedCornerShape(16.dp)) { open = true }.padding(horizontal = 8.dp, vertical = 10.dp)) {
    Text(title, style = Type.row)
    Text(time, Modifier.padding(top = 1.dp), style = Type.second, color = LocalPaint.current.ink2)
    SeedStrip(session.startLevel, session.endLevel)
  }
  if (open) Sheet(title, { open = false }) {
    Lead(time)
    if (session.charging) {
      InfoRow(stringResource(R.string.battery_added), formatMah(session.addedMah))
      InfoRow(stringResource(R.string.battery_peak_power), formatPower(session.peakPowerW))
      InfoRow(stringResource(R.string.battery_charger), stringResource(session.charger.label))
      if (session.quality > 0) InfoRow(stringResource(R.string.battery_quality_score), "${session.quality}, ${stringResource(qualityTier(session.quality).label).lowercase()}")
    } else {
      InfoRow(stringResource(R.string.battery_screen_on), formatDuration(session.screenOnMs))
      InfoRow(stringResource(R.string.battery_screen_off), formatDuration(session.screenOffMs))
      InfoRow(stringResource(R.string.battery_deep_sleep), formatDuration(session.deepSleepMs))
    }
    InfoRow(stringResource(R.string.battery_peak_temp), formatTemp(session.peakTempC))
  }
}
