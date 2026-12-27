package com.c0d3h01.androidtweaker.feature.device

import com.c0d3h01.androidtweaker.ui.components.RowGroup
import com.c0d3h01.androidtweaker.ui.components.NavRow
import com.c0d3h01.androidtweaker.ui.components.StatGroup
import com.c0d3h01.androidtweaker.ui.components.Stat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.NetworkState
import com.c0d3h01.androidtweaker.domain.device.NetworkTransport
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.Caption
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Skeleton
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals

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
    device?.let { item(key = "maker") { Caption(listOfNotNull(it.manufacturer, it.soc).joinToString(", ")) } }
    item(key = "live") {
      RowGroup { NavRow(stringResource(R.string.device_live_monitor), description = stringResource(R.string.device_live_monitor_desc), onClick = onOpenMonitor) }
    }
    item(key = "capacity") {
      StatGroup(
        listOf(
          Stat(stringResource(R.string.device_memory), "${formatBytes(snap?.memory?.usedBytes)} / ${formatBytes(snap?.memory?.totalBytes)}"),
          Stat(stringResource(R.string.device_storage), "${formatBytes(snap?.storage?.usedBytes)} / ${formatBytes(snap?.storage?.totalBytes)}"),
        ),
        columns = 2,
      )
    }
    item(key = "status") {
      val system = state.system
      val hottest = snap?.thermal?.maxByOrNull { it.tempC }
      StatGroup(
        listOf(
          Stat(stringResource(R.string.device_hottest), hottest?.let { formatTemp(it.tempC) } ?: "—", LocalSignals.current.bad.takeIf { (hottest?.tempC ?: 0f) > 45f }),
          Stat(stringResource(R.string.device_thermal_state), thermalLabel(system?.thermalStatus)),
          Stat(stringResource(R.string.device_battery_saver), stringResource(if (system?.powerSaver == true) R.string.state_on else R.string.state_off)),
          Stat(stringResource(R.string.device_network), networkLabel(system?.network?.state, system?.network?.transport)),
        ),
        columns = 2,
      )
    }
    item(key = "about") {
      SectionHeader(stringResource(R.string.device_about))
      AppCard {
        if (device == null) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { repeat(5) { Skeleton() } }
        } else {
          InfoRow(stringResource(R.string.device_android), "${device.android}, API ${device.sdk}")
          device.securityPatch?.let { InfoRow(stringResource(R.string.device_patch), it) }
          InfoRow(stringResource(R.string.device_soc), device.soc ?: "—")
          InfoRow(stringResource(R.string.device_abi), device.abi ?: "—")
          InfoRow(stringResource(R.string.device_kernel), device.kernel ?: "—")
          InfoRow(stringResource(R.string.device_cores), snap.cpu.cores.size.toString())
          snap.gpu?.model?.let { InfoRow(stringResource(R.string.device_gpu), it) }
          state.system?.resolution?.let { InfoRow(stringResource(R.string.device_display), "$it, ${state.system.refreshRateHz?.toInt() ?: "—"} Hz") }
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

