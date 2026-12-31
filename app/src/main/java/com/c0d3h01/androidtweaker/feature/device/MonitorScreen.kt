package com.c0d3h01.androidtweaker.feature.device

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.CoreSample
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.device.formatHz
import com.c0d3h01.androidtweaker.domain.device.formatKHz
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.Sub
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.Ends
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val COLUMNS = 24

@Composable
fun MonitorScreen(onBack: () -> Unit, model: DeviceViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  MonitorContent(state, onBack)
}

@Composable
fun MonitorContent(state: DeviceUiState, onBack: () -> Unit) {
  val snap = state.snapshot
  val paint = LocalPaint.current
  val sampledAt = snap?.capturedAt
  val fresh by produceState(false, sampledAt, state.lastReadFailed) {
    val remaining = if (sampledAt == null) 0L else 6_000L - (System.currentTimeMillis() - sampledAt)
    value = !state.lastReadFailed && remaining in 1L..6_000L
    if (value) { delay(remaining); value = false }
  }
  Page(
    stringResource(R.string.device_live_monitor), onBack = onBack,
    actions = {
      val label = when {
        fresh -> R.string.monitor_live
        snap != null -> R.string.monitor_stale
        state.loading -> R.string.monitor_waiting
        else -> R.string.monitor_missing
      }
      Pill(stringResource(label), if (fresh) paint.mode.fill else paint.off, Modifier.padding(end = 8.dp))
    },
  ) {
    if (snap == null) {
      item(key = "none") {
        if (state.loading) Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { Spinner(size = 36.dp) }
        else EmptyState(Icons.Activity, stringResource(R.string.monitor_missing))
      }
      return@Page
    }
    item(key = "captured") { Sub(stringResource(R.string.monitor_captured, DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(snap.capturedAt)))) }
    item(key = "cpu") {
      var help by remember { mutableStateOf(false) }
      Section(
        stringResource(R.string.monitor_cpu_title), action = stringResource(R.string.about), onAction = { help = true },
        foot = stringResource(if (snap.cpu.cores.isEmpty()) R.string.monitor_cpu_hidden else R.string.monitor_load_note),
      ) {
        Pad {
          PartHead(
            stringResource(R.string.monitor_in_use, state.cpuLoad.lastOrNull()?.let { "${it.roundToInt()}%" } ?: "—"),
            stringResource(R.string.monitor_cores_online, snap.cpu.onlineCount, snap.cpu.cores.size),
          )
          if (snap.cpu.cores.isNotEmpty()) Cores(snap.cpu.cores)
          if (state.cpuLoad.size >= 2) {
            val shown = state.cpuLoad.takeLast(COLUMNS)
            SeedChart(List(COLUMNS - shown.size) { ChartColumn(null, "—") } + shown.map { ChartColumn(it / 100f, "${it.roundToInt()}%") }, rows = 6)
          }
        }
      }
      if (help) HelpSheet(R.string.monitor_cpu_usage, R.string.monitor_cpu_help) { help = false }
    }
    if (snap.cpu.clusters.isNotEmpty()) item(key = "clusters") {
      Section(stringResource(R.string.monitor_clusters)) {
        snap.cpu.clusters.forEach { cluster ->
          val cores = pluralStringResource(R.plurals.monitor_core_count, cluster.cores.size, cluster.cores.size)
          InfoRow(
            cluster.label.lowercase().replaceFirstChar { it.uppercase() }, formatKHz(cluster.curKHz),
            description = "${span(formatKHz(cluster.minKHz), formatKHz(cluster.maxKHz))}, $cores",
          )
        }
      }
    }
    snap.gpu?.let { gpu ->
      item(key = "gpu") {
        Section(stringResource(R.string.monitor_gpu)) {
          Pad {
            PartHead(gpu.model ?: "—", stringResource(R.string.monitor_load, gpu.busyPercent?.let { "$it%" } ?: "—"))
            DotMeter(gpu.busyPercent?.div(100f))
          }
          InfoRow(stringResource(R.string.monitor_clock), formatHz(gpu.curHz))
          InfoRow(stringResource(R.string.monitor_range), span(formatHz(gpu.minHz), formatHz(gpu.maxHz)))
          gpu.governor?.let { InfoRow(stringResource(R.string.monitor_governor), it) }
          gpu.tempC?.let { InfoRow(stringResource(R.string.battery_temperature), formatTemp(it)) }
        }
      }
    }
    item(key = "thermal") {
      Section(stringResource(R.string.monitor_thermal)) {
        if (snap.thermal.isEmpty()) {
          EmptyState(
            Icons.Lock, stringResource(R.string.monitor_thermal_hidden), stringResource(R.string.monitor_thermal_hidden_body),
            if (!state.mode.hasShell) stringResource(R.string.access_connect) else null, LocalShowAccess.current,
          )
        }
        if (snap.thermal.isNotEmpty()) Pad {
          snap.thermal.forEach { zone -> MeterRow(zone.name, (zone.tempC - 20f) / 70f, formatTemp(zone.tempC), color = heatColor(zone.tempC)) }
        }
      }
    }
    snap.memory?.let { memory ->
      item(key = "memory") {
        Section(stringResource(R.string.device_memory)) {
          Pad {
            PartHead(stringResource(R.string.monitor_memory_used, short(memory.usedBytes, memory.totalBytes), whole(memory.totalBytes)), null)
            DotMeter(memory.usedFraction)
          }
          memory.swapTotalBytes?.takeIf { it > 0 }?.let { swap ->
            InfoRow(stringResource(R.string.monitor_swap), stringResource(R.string.monitor_swap_of, formatBytes(memory.swapFreeBytes?.let { swap - it }), formatBytes(swap)))
          }
          memory.zramBytes?.let { InfoRow(stringResource(R.string.device_zram), formatBytes(it)) }
        }
      }
    }
    item(key = "compare") { WorkloadComparison(state.comparisonSamples, fresh) }
  }
}

/** Such as "220 to 719 MHz". The unit stands once if both ends share it. */
@Composable
private fun span(from: String, to: String): String =
  stringResource(R.string.monitor_span, if (from.substringAfter('\u00A0', "-") == to.substringAfter('\u00A0', "")) from.substringBefore('\u00A0') else from, to)

/** The main reading of a part, and a second one at the end of the line. */
@Composable
private fun PartHead(title: String, value: String?) = Ends(
  Modifier.fillMaxWidth().padding(bottom = 14.dp), start = { Text(title, style = Type.strong) },
  end = { if (value != null) Text(value, style = Type.value.copy(fontSize = 15.sp), color = LocalPaint.current.ink2, textAlign = TextAlign.End) },
)

@Composable
internal fun heatColor(temp: Float): Color = with(LocalPaint.current) { if (temp >= 55f) bad else if (temp >= 42f) warn else mode.fill }

/** One circle for each core: the faster it runs, the bigger. */
@Composable
private fun Cores(cores: List<CoreSample>) {
  val paint = LocalPaint.current
  Column(Modifier.padding(bottom = 18.dp)) {
    cores.chunked(8).forEach { row ->
      Row(Modifier.fillMaxWidth()) {
        row.forEach { core ->
          val load by animateFloatAsState(if (core.online) core.load ?: 0f else 0f, motionOrSnap(Motion.fade(700)), label = "core")
          val color by animateColorAsState(if (core.online) paint.mode.fill else paint.off, Motion.fade(), label = "coreColor")
          Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(46.dp)) { drawCircle(color, minOf(21.dp.toPx(), size.width / 2) * (0.25f + 0.75f * load)) }
            Text("${core.index}", Modifier.padding(top = 2.dp), style = Type.label.copy(fontSize = 12.5.sp), color = paint.ink2)
          }
        }
        repeat(if (cores.size > 8) 8 - row.size else 0) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

@Composable
private fun WorkloadComparison(samples: List<ComparisonSample>, fresh: Boolean) {
  var baselineAt by rememberSaveable { mutableStateOf<Long?>(null) }
  var baseline by rememberSaveable { mutableStateOf<String?>(null) }
  var result by rememberSaveable { mutableStateOf<String?>(null) }
  val baselineEnd = baselineAt
  val latest = samples.lastOrNull()
  val ready = fresh && samples.size == 10 && latest != null &&
    latest.at - samples.first().at in 15_000L..30_000L &&
    (baselineEnd == null || samples.first().at > baselineEnd)
  val clock = samples.mapNotNull { it.clockKHz }.takeIf { it.size == samples.size && it.isNotEmpty() }?.average()?.toLong()
  val temp = samples.mapNotNull { it.temperatureC }.takeIf { it.size == samples.size && it.isNotEmpty() }?.average()?.toFloat()
  val power = samples.mapNotNull { it.drawW }.takeIf { it.size == samples.size && it.isNotEmpty() }?.average()?.toFloat()
  val summary = stringResource(R.string.monitor_comparison_values, formatKHz(clock), formatTemp(temp), formatPower(power))

  Section(stringResource(R.string.monitor_comparison), foot = stringResource(R.string.monitor_comparison_note)) {
    baseline?.let { InfoRow(stringResource(R.string.monitor_baseline), it) }
    result?.let { InfoRow(stringResource(R.string.monitor_after), it) }
    if (result == null) {
      ActionRow(stringResource(if (baselineEnd == null) R.string.monitor_capture_baseline else R.string.monitor_capture_after), enabled = ready) {
        if (baselineEnd == null) {
          baselineAt = latest?.at
          baseline = summary
        } else {
          result = summary
        }
      }
    }
    if (baselineEnd != null) ActionRow(stringResource(R.string.monitor_clear_comparison), danger = true) {
      baselineAt = null
      baseline = null
      result = null
    }
  }
}
