package com.c0d3h01.androidtweaker.feature.device

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.CoreSample
import com.c0d3h01.androidtweaker.domain.device.ThermalZone
import com.c0d3h01.androidtweaker.domain.device.formatHz
import com.c0d3h01.androidtweaker.domain.device.formatKHz
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.charts.ChartColumn
import com.c0d3h01.androidtweaker.ui.components.charts.DotMeter
import com.c0d3h01.androidtweaker.ui.components.charts.MeterRow
import com.c0d3h01.androidtweaker.ui.components.charts.SeedChart
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.ActionRow
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.Ends
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.components.sheets.HelpSheet
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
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
    item(key = "cpu") {
      var help by remember { mutableStateOf(false) }
      Section(
        stringResource(R.string.monitor_cpu_title), action = stringResource(R.string.about), onAction = { help = true },
        foot = if (snap.cpu.cores.isEmpty()) stringResource(R.string.monitor_cpu_hidden) else null,
      ) {
        PartHead(
          state.cpuLoad.lastOrNull()?.let { stringResource(R.string.monitor_in_use, "${it.roundToInt()}%") } ?: stringResource(R.string.monitor_clocks),
          stringResource(R.string.monitor_cores_online, snap.cpu.onlineCount, snap.cpu.cores.size),
        )
        if (snap.cpu.cores.isNotEmpty()) Cores(snap.cpu.cores)
        if (state.cpuLoad.size >= 2) {
          val shown = state.cpuLoad.takeLast(COLUMNS)
          SeedChart(List(COLUMNS - shown.size) { ChartColumn(null, "—") } + shown.map { ChartColumn(it / 100f, "${it.roundToInt()}%") }, Modifier.padding(bottom = 6.dp), rows = 4)
        }
        if (snap.cpu.clusters.isNotEmpty()) StatGrid(snap.cpu.clusters.map { Stat(it.label.lowercase().replaceFirstChar { c -> c.uppercase() }, formatKHz(it.curKHz)) })
        if (state.cpuLoad.isEmpty() && !state.mode.hasShell) Hidden(R.string.monitor_cpu_needs)
      }
      if (help) HelpSheet(R.string.monitor_cpu_usage, R.string.monitor_cpu_help) { help = false }
    }
    val gpu = snap.gpu
    if (gpu != null || !state.mode.hasShell) item(key = "gpu") {
      Section(stringResource(R.string.monitor_gpu), foot = gpu?.governor?.let { "${stringResource(R.string.monitor_governor)} $it" }) {
        if (gpu != null) {
          PartHead(gpu.model ?: "—", gpu.busyPercent?.let { stringResource(R.string.monitor_load, "$it%") })
          gpu.busyPercent?.let { DotMeter(it / 100f, Modifier.padding(bottom = 6.dp)) }
        }
        if (gpu?.curHz != null || gpu?.tempC != null) StatGrid(
          listOf(
            Stat(stringResource(R.string.monitor_clock), formatHz(gpu.curHz)),
            Stat(stringResource(R.string.monitor_range), span(formatHz(gpu.minHz), formatHz(gpu.maxHz))),
            Stat(stringResource(R.string.monitor_heat), formatTemp(gpu.tempC)),
          ),
        ) else if (!state.mode.hasShell) Hidden(R.string.monitor_gpu_needs)
      }
    }
    item(key = "thermal") {
      Section(stringResource(R.string.monitor_thermal)) {
        if (snap.thermal.isNotEmpty()) ThermalGrid(snap.thermal)
        if (!state.mode.hasShell) Hidden(if (snap.thermal.isEmpty()) R.string.monitor_thermal_needs else R.string.monitor_others_need)
        else if (snap.thermal.isEmpty()) Foot(stringResource(R.string.monitor_thermal_hidden))
      }
    }
    snap.memory?.let { memory ->
      item(key = "memory") {
        Section(stringResource(R.string.device_memory)) {
          val swap = memory.swapTotalBytes?.takeIf { it > 0 }
          PartHead(
            stringResource(R.string.monitor_memory_used, short(memory.usedBytes, memory.totalBytes), whole(memory.totalBytes)),
            listOfNotNull(
              swap?.let { total -> stringResource(R.string.monitor_swap_line, memory.swapFreeBytes?.let { free -> short(total - free, total) } ?: "—", whole(total)) },
              memory.zramBytes?.takeIf { it > 0 }?.let { stringResource(R.string.monitor_zram, whole(it)) },
            ).joinToString(", ").ifEmpty { null },
          )
          DotMeter(memory.usedFraction)
        }
      }
    }
    item(key = "compare") { WorkloadComparison(state.comparisonSamples, fresh) }
  }
}

/** Something that Android hides from apps. A tap says how to see it. */
@Composable
private fun Hidden(text: Int) {
  val show = LocalShowAccess.current
  val quiet = LocalPaint.current.ink2
  Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button) { show(Need.SHELL) }.heightIn(min = 46.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
  ) {
    Icon(Icons.Lock, null, Modifier.size(17.dp), tint = quiet)
    Text(stringResource(text), style = Type.row, color = quiet)
  }
}

/** The sensors side by side, in one column where the names need the room. */
@Composable
private fun ThermalGrid(zones: List<ThermalZone>) = BoxWithConstraints {
  val columns = (maxWidth / (150.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 2)
  Column {
    zones.chunked(columns).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        row.forEach { MeterRow(it.name, (it.tempC - 20f) / 70f, "${it.tempC.roundToInt()}°", Modifier.weight(1f), heatColor(it.tempC), labelWidth = 58.dp, valueWidth = 30.dp) }
        repeat(columns - row.size) { Box(Modifier.weight(1f)) }
      }
    }
  }
}

/** Such as "220–719 MHz". The unit stands once if both ends share it. */
@Composable
private fun span(from: String, to: String): String =
  stringResource(R.string.monitor_span, if (from.substringAfter('\u00A0', "-") == to.substringAfter('\u00A0', "")) from.substringBefore('\u00A0') else from, to)

/** The main reading of a part, and a second one at the end of the line. */
@Composable
private fun PartHead(title: String, value: String?) = Ends(
  Modifier.fillMaxWidth().padding(bottom = 8.dp), start = { Text(title, style = Type.strong.copy(fontSize = 14.5.sp)) },
  end = { if (value != null) Text(value, style = Type.value.copy(fontSize = 13.5.sp), color = LocalPaint.current.ink2, textAlign = TextAlign.End) },
)

@Composable
internal fun heatColor(temp: Float): Color = with(LocalPaint.current) { if (temp >= 55f) bad else if (temp >= 42f) warn else mode.fill }

/** One circle for each core: the faster it runs, the bigger. */
@Composable
private fun Cores(cores: List<CoreSample>) {
  val paint = LocalPaint.current
  Column(Modifier.padding(bottom = 6.dp)) {
    cores.chunked(8).forEach { row ->
      Row(Modifier.fillMaxWidth()) {
        row.forEach { core ->
          val load by animateFloatAsState(if (core.online) core.load ?: 0f else 0f, motionOrSnap(Motion.fade(700)), label = "core")
          val color by animateColorAsState(if (core.online) paint.mode.fill else paint.off, Motion.fade(), label = "coreColor")
          Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(30.dp)) { drawCircle(color, minOf(15.dp.toPx(), size.width / 2) * (0.25f + 0.75f * load)) }
            Text("${core.index}", style = Type.label, color = paint.ink2)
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
