package com.c0d3h01.androidtweaker.feature.device

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.TextButton
import com.c0d3h01.androidtweaker.domain.battery.formatPower
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.c0d3h01.androidtweaker.ui.components.FeatureInfo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.CoreSample
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.device.formatHz
import com.c0d3h01.androidtweaker.domain.device.formatKHz
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.AreaChart
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ChartPoint
import com.c0d3h01.androidtweaker.ui.components.EmptyState
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RingGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Skeleton
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
fun MonitorScreen(onBack: () -> Unit, model: DeviceViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  MonitorContent(state, onBack)
}

@Composable
fun MonitorContent(state: DeviceUiState, onBack: () -> Unit) {
  val snap = state.snapshot
  val signals = LocalSignals.current
  val sampledAt = snap?.capturedAt
  val fresh by produceState(false, sampledAt, state.lastReadFailed) {
    val remaining = if (sampledAt == null) 0L else 6_000L - (System.currentTimeMillis() - sampledAt)
    value = !state.lastReadFailed && remaining in 1L..6_000L
    if (value) { delay(remaining); value = false }
  }
  ScreenScaffold(
    title = stringResource(R.string.device_live_monitor),
    onBack = onBack,
    actions = {
      val label = when {
        fresh -> R.string.monitor_live
        snap != null -> R.string.monitor_stale
        state.loading -> R.string.monitor_waiting
        else -> R.string.monitor_missing
      }
      StatusPill(stringResource(label), if (fresh) signals.good else MaterialTheme.colorScheme.onSurfaceVariant,
        dot = fresh)
    },
  ) {
    if (snap == null) {
      if (!state.loading) item { Caption(stringResource(R.string.monitor_missing)) }
      else item { AppCard { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(6) { Skeleton(height = 22.dp) } } } }
      return@ScreenScaffold
    }
    item(key = "captured") {
      Caption(stringResource(R.string.monitor_captured, DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(snap.capturedAt))))
    }
    item(key = "compare") { WorkloadComparison(state.comparisonSamples, fresh) }
    item(key = "cores") {
      AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.monitor_cpu), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RollingText(formatKHz(snap.cpu.peakKHz), Readout.large)
            Text(stringResource(R.string.monitor_cores_online, snap.cpu.onlineCount, snap.cpu.cores.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          FeatureInfo(R.string.monitor_cpu_usage, R.string.monitor_cpu_help)
        }
        InfoRow(stringResource(R.string.monitor_cpu_usage), state.cpuLoad.lastOrNull()?.let { "${it.roundToInt()}%" } ?: "—")
        if (snap.cpu.cores.isNotEmpty()) {
          Caption(stringResource(R.string.monitor_load_note))
        }
        VSpace(16.dp)
        if (snap.cpu.cores.isEmpty()) {
          Caption(stringResource(R.string.monitor_cpu_hidden))
        } else {
          CoreBars(snap.cpu.cores)
        }
        if (state.cpuLoad.size >= 2) {
          VSpace(16.dp)
          AreaChart(
            points = state.cpuLoad.mapIndexed { i, v -> ChartPoint(i.toFloat(), v) },
            color = MaterialTheme.colorScheme.primary,
            height = 96.dp, minY = 0f, maxY = 100f,
            label = { "${it.y.toInt()}%" },
          )
        }
      }
    }
    items(snap.cpu.clusters.size, key = { "cluster$it" }) { i ->
      val cluster = snap.cpu.clusters[i]
      AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(cluster.label.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
          cluster.governor?.let { StatusPill(it, MaterialTheme.colorScheme.secondary) }
        }
        RollingText(formatKHz(cluster.curKHz), Readout.medium)
        Text("${formatKHz(cluster.minKHz)} – ${formatKHz(cluster.maxKHz)} · ${cluster.cores.size} × CPU", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val history = state.clusterHistory[cluster.key].orEmpty()
        if (history.size >= 2) {
          VSpace(10.dp)
          AreaChart(
            history.mapIndexed { x, v -> ChartPoint(x.toFloat(), v) }, MaterialTheme.colorScheme.secondary, height = 72.dp,
            minY = (cluster.minKHz ?: 0L).toFloat(), maxY = (cluster.maxKHz ?: history.max().toLong()).toFloat(),
            label = { formatKHz(it.y.toLong()) },
          )
        }
      }
    }
    snap.gpu?.let { gpu ->
      item(key = "gpu") {
        AppCard {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text(stringResource(R.string.monitor_gpu), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(gpu.model ?: "—", style = MaterialTheme.typography.titleMedium)
              RollingText(formatHz(gpu.curHz), Readout.medium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              RingGauge(gpu.busyPercent?.div(100f), MaterialTheme.colorScheme.tertiary, size = 64.dp, stroke = 7.dp)
              Text(gpu.busyPercent?.let { "$it%" } ?: "—", style = Readout.small, modifier = Modifier.padding(top = 4.dp))
            }
          }
          VSpace(8.dp)
          InfoRow(stringResource(R.string.monitor_range), "${formatHz(gpu.minHz)} – ${formatHz(gpu.maxHz)}")
          gpu.governor?.let { InfoRow(stringResource(R.string.monitor_governor), it) }
          gpu.tempC?.let { InfoRow(stringResource(R.string.battery_temperature), formatTemp(it)) }
        }
      }
    }
    item(key = "thermal") {
      SectionHeader(stringResource(R.string.monitor_thermal))
      AppCard {
        if (snap.thermal.isEmpty()) {
          EmptyState(Icons.Rounded.Lock, stringResource(R.string.monitor_thermal_hidden), body = stringResource(R.string.monitor_thermal_hidden_body), action = if (!state.mode.hasShell) stringResource(R.string.access_connect) else null, onAction = LocalShowAccess.current)
        } else {
          snap.thermal.forEach { zone ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(zone.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(84.dp))
              LinearMeter((zone.tempC - 20f) / 70f, heatColor(zone.tempC), Modifier.weight(1f))
              Text(formatTemp(zone.tempC), style = Readout.small, textAlign = TextAlign.End, modifier = Modifier.width(76.dp))
            }
          }
        }
        if (state.hottest.size >= 2) {
          VSpace(12.dp)
          AreaChart(state.hottest.mapIndexed { i, v -> ChartPoint(i.toFloat(), v) }, signals.warn, height = 80.dp, label = { formatTemp(it.y) })
        }
      }
    }
    snap.memory?.let { mem ->
      item(key = "memory") {
        SectionHeader(stringResource(R.string.device_memory))
        AppCard {
          Row(verticalAlignment = Alignment.Bottom) {
            RollingText(formatBytes(mem.usedBytes), Readout.large)
            Text(" / ${formatBytes(mem.totalBytes)}", style = Readout.small, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
          }
          VSpace(8.dp)
          LinearMeter(mem.usedFraction, MaterialTheme.colorScheme.primary, height = 12.dp)
          VSpace(8.dp)
          if (mem.swapTotalBytes != null && mem.swapTotalBytes!! > 0) {
            InfoRow(stringResource(R.string.monitor_swap), "${formatBytes(mem.swapFreeBytes?.let { mem.swapTotalBytes!! - it })} / ${formatBytes(mem.swapTotalBytes)}")
          }
          mem.zramBytes?.let { InfoRow(stringResource(R.string.device_zram), formatBytes(it)) }
        }
      }
    }
  }
}

@Composable
private fun heatColor(temp: Float): Color {
  val s = LocalSignals.current
  return when {
    temp >= 55f -> s.bad
    temp >= 42f -> s.warn
    else -> s.good
  }
}

/** One animated vertical bar per core; colour shifts from cool to hot with clock position. */
@Composable
private fun CoreBars(cores: List<CoreSample>) {
  val c = MaterialTheme.colorScheme
  Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    cores.forEach { core ->
      val load by animateFloatAsState(if (core.online) core.load ?: 0f else 0f, Motion.spatial(), label = "core${core.index}")
      val color by animateColorAsState(if (!core.online) c.outlineVariant else lerp(c.secondary, c.primary, load), Motion.effects(), label = "coreColor${core.index}")
      val track = c.surfaceContainerHighest
      Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
          val r = CornerRadius(size.width / 3)
          drawRoundRect(track, cornerRadius = r)
          val h = size.height * load
          drawRoundRect(color, topLeft = Offset(0f, size.height - h), size = Size(size.width, h), cornerRadius = r)
        }
        Text("${core.index}", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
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

  AppCard {
    Text(stringResource(R.string.monitor_comparison), style = MaterialTheme.typography.titleMedium)
    Caption(stringResource(R.string.monitor_comparison_note))
    baseline?.let { InfoRow(stringResource(R.string.monitor_baseline), it) }
    result?.let { InfoRow(stringResource(R.string.monitor_after), it) }
    if (result == null) {
      TextButton(enabled = ready, onClick = {
        if (baselineEnd == null) {
          baselineAt = latest?.at
          baseline = summary
        } else {
          result = summary
        }
      }) { Text(stringResource(if (baselineEnd == null) R.string.monitor_capture_baseline else R.string.monitor_capture_after)) }
    }
    if (baselineEnd != null) TextButton(onClick = {
      baselineAt = null
      baseline = null
      result = null
    }) { Text(stringResource(R.string.monitor_clear_comparison)) }
  }
}
