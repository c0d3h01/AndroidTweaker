package com.c0d3h01.androidtweaker.feature.device

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.NetworkState
import com.c0d3h01.androidtweaker.domain.device.NetworkTransport
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.domain.device.formatKHz
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.ShapedIcon
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.LinearMeter
import com.c0d3h01.androidtweaker.ui.components.RingGauge
import com.c0d3h01.androidtweaker.ui.components.RollingText
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Skeleton
import com.c0d3h01.androidtweaker.ui.components.Sparkline
import com.c0d3h01.androidtweaker.ui.components.StatTile
import com.c0d3h01.androidtweaker.ui.components.TileGrid
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

@Composable
fun DeviceScreen(onBack: () -> Unit, onOpenMonitor: () -> Unit, model: DeviceViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  DeviceContent(state, onBack, onOpenMonitor)
}

@Composable
fun DeviceContent(state: DeviceUiState, onBack: () -> Unit, onOpenMonitor: () -> Unit) {
  val snap = state.snapshot
  val device = snap?.device
  ScreenScaffold(
    onBack = onBack,
    title = device?.model ?: stringResource(R.string.nav_device),
  ) {
    device?.let { item(key = "maker") { Caption(listOfNotNull(it.manufacturer, it.soc).joinToString(" · ")) } }
    item(key = "live") {
      AppCard(onClick = onOpenMonitor, container = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
        val on = MaterialTheme.colorScheme.onPrimaryContainer
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(Icons.Rounded.MonitorHeart, shape = Silhouette.SoftBurst, container = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary, size = 48.dp)
          Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(R.string.device_live_monitor), style = MaterialTheme.typography.titleLargeEmphasized, color = on)
            Text(stringResource(R.string.device_live_monitor_desc), style = MaterialTheme.typography.bodySmall, color = on.copy(alpha = 0.8f))
          }
        }
        VSpace(16.dp)
        Row(verticalAlignment = Alignment.Bottom) {
          Column(Modifier.padding(end = 16.dp)) {
            Text(stringResource(R.string.monitor_cpu), style = MaterialTheme.typography.labelMedium, color = on.copy(alpha = 0.8f))
            RollingText(formatKHz(snap?.cpu?.peakKHz), Readout.large, color = on)
          }
          Sparkline(state.cpuPeak, on, Modifier.weight(1f), height = 56.dp)
        }
      }
    }
    item(key = "capacity") {
      val memory = snap?.memory
      val storage = snap?.storage
      TileGrid(
        listOf(
          { m ->
            StatTile(stringResource(R.string.device_memory), memory?.let { formatBytes(it.usedBytes) } ?: "—", Icons.Rounded.Memory, m) {
              LinearMeter(memory?.usedFraction, MaterialTheme.colorScheme.primary)
              Text(stringResource(R.string.device_of_total, formatBytes(memory?.totalBytes)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
          },
          { m ->
            StatTile(stringResource(R.string.device_storage), storage?.let { formatBytes(it.usedBytes) } ?: "—", Icons.Rounded.SdStorage, m, tint = MaterialTheme.colorScheme.secondary, shape = Silhouette.Pill) {
              LinearMeter(storage?.usedFraction, MaterialTheme.colorScheme.secondary)
              Text(stringResource(R.string.device_of_total, formatBytes(storage?.totalBytes)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
          },
        ),
      )
    }
    item(key = "status") {
      val system = state.system
      val signals = LocalSignals.current
      val hottest = snap?.thermal?.maxByOrNull { it.tempC }
      TileGrid(
        listOf(
          { m -> StatTile(stringResource(R.string.device_hottest), hottest?.let { "${formatTemp(it.tempC)}" } ?: "—", Icons.Rounded.Thermostat, m, tint = if ((hottest?.tempC ?: 0f) > 45f) signals.bad else signals.good, shape = Silhouette.Sunny) },
          { m -> StatTile(stringResource(R.string.device_thermal_state), thermalLabel(system?.thermalStatus), Icons.Rounded.Thermostat, m, tint = MaterialTheme.colorScheme.tertiary, shape = Silhouette.Flower) },
          { m -> StatTile(stringResource(R.string.device_battery_saver), stringResource(if (system?.powerSaver == true) R.string.state_on else R.string.state_off), Icons.Rounded.BatterySaver, m, shape = Silhouette.Gem) },
          { m -> StatTile(stringResource(R.string.device_network), networkLabel(system?.network?.state, system?.network?.transport), Icons.Rounded.NetworkCheck, m, tint = MaterialTheme.colorScheme.secondary, shape = Silhouette.Clover) },
        ),
      )
    }
    item(key = "about") {
      SectionHeader(stringResource(R.string.device_about))
      AppCard(container = MaterialTheme.colorScheme.surfaceContainerLow) {
        if (device == null) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { repeat(5) { Skeleton() } }
        } else {
          InfoRow(stringResource(R.string.device_android), "${device.android} · API ${device.sdk}")
          device.securityPatch?.let { InfoRow(stringResource(R.string.device_patch), it) }
          InfoRow(stringResource(R.string.device_soc), device.soc ?: "—")
          InfoRow(stringResource(R.string.device_abi), device.abi ?: "—")
          InfoRow(stringResource(R.string.device_kernel), device.kernel ?: "—")
          InfoRow(stringResource(R.string.device_cores), snap.cpu.cores.size.toString())
          snap.gpu?.model?.let { InfoRow(stringResource(R.string.device_gpu), it) }
          state.system?.resolution?.let { InfoRow(stringResource(R.string.device_display), "$it · ${state.system.refreshRateHz?.toInt() ?: "—"} Hz") }
          snap.memory?.zramBytes?.let { InfoRow(stringResource(R.string.device_zram), formatBytes(it)) }
        }
      }
    }
  }
}

@Composable
private fun thermalLabel(status: Int?): String = stringResource(
  when (status) {
    null -> R.string.unknown
    0 -> R.string.thermal_none
    1 -> R.string.thermal_light
    2 -> R.string.thermal_moderate
    3 -> R.string.thermal_severe
    4 -> R.string.thermal_critical
    else -> R.string.thermal_shutdown
  },
)

@Composable
private fun networkLabel(state: NetworkState?, transport: NetworkTransport?): String = when (state) {
  null -> "—"
  NetworkState.DISCONNECTED -> stringResource(R.string.net_offline)
  NetworkState.CAPTIVE_PORTAL -> stringResource(R.string.net_captive)
  else -> stringResource(
    when (transport) {
      NetworkTransport.WI_FI -> R.string.net_wifi
      NetworkTransport.CELLULAR -> R.string.net_cellular
      NetworkTransport.ETHERNET -> R.string.net_ethernet
      NetworkTransport.VPN -> R.string.net_vpn
      NetworkTransport.BLUETOOTH -> R.string.net_bluetooth
      else -> R.string.net_connected
    },
  )
}

