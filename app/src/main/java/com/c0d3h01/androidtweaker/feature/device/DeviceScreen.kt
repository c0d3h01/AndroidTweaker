package com.c0d3h01.androidtweaker.feature.device

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.battery.formatTemp
import com.c0d3h01.androidtweaker.domain.device.NetworkState
import com.c0d3h01.androidtweaker.domain.device.NetworkTransport
import com.c0d3h01.androidtweaker.domain.device.formatBytes
import com.c0d3h01.androidtweaker.ui.components.charts.Stat
import com.c0d3h01.androidtweaker.ui.components.charts.StatGrid
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.page.Sub
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import java.util.Locale

@Composable
fun DeviceScreen(onBack: () -> Unit, onOpenMonitor: () -> Unit, model: DeviceViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  DeviceContent(state, onBack, onOpenMonitor)
}

@Composable
fun DeviceContent(state: DeviceUiState, onBack: () -> Unit, onOpenMonitor: () -> Unit) {
  val snap = state.snapshot
  val device = snap?.device
  Page(
    device?.model ?: stringResource(R.string.nav_device), onBack = onBack,
    actions = { WordButton(stringResource(R.string.device_live_monitor), onClick = onOpenMonitor) },
  ) {
    device?.let { item(key = "maker") { Sub(listOfNotNull(it.manufacturer, it.soc).joinToString(", ")) } }
    item(key = "status") {
      val system = state.system
      val hottest = snap?.thermal?.maxByOrNull { it.tempC }
      Section {
        StatGrid(
          listOf(
            share(R.string.device_memory, snap?.memory?.usedBytes, snap?.memory?.totalBytes),
            share(R.string.device_storage, snap?.storage?.usedBytes, snap?.storage?.totalBytes),
            Stat(stringResource(R.string.device_network), networkLabel(system?.network?.state, system?.network?.transport)),
            Stat(stringResource(if (hottest == null || hottest.name != DeviceViewModel.BATTERY_ZONE || snap.thermal.size > 1) R.string.device_hottest else R.string.home_battery_heat), formatTemp(hottest?.tempC), color = hottest?.let { heatColor(it.tempC) }.takeIf { (hottest?.tempC ?: 0f) >= 42f }),
            Stat(stringResource(R.string.device_thermal_state), thermalLabel(system?.thermalStatus)),
            Stat(stringResource(R.string.device_battery_saver), stringResource(if (system?.powerSaver == true) R.string.state_on else R.string.state_off)),
          ),
        )
      }
    }
    if (device != null) item(key = "about") {
      Section(stringResource(R.string.device_about)) {
        InfoRow(stringResource(R.string.device_android), "${device.android}, API ${device.sdk}")
        device.securityPatch?.let { InfoRow(stringResource(R.string.device_patch), it) }
        InfoRow(stringResource(R.string.device_abi), device.abi ?: "—")
        InfoRow(stringResource(R.string.device_kernel), device.kernel?.split('-')?.take(2)?.joinToString("-") ?: "—")
        InfoRow(stringResource(R.string.device_cores), snap.cpu.cores.size.toString())
        state.system?.resolution?.let { InfoRow(stringResource(R.string.device_display), "$it, ${state.system.refreshRateHz?.toInt() ?: "—"} Hz") }
        snap.memory?.zramBytes?.let { InfoRow(stringResource(R.string.device_zram), formatBytes(it)) }
      }
    }
  }
}

/** Such as "10.2 of 16 GB", with the first number large. */
@Composable
private fun share(label: Int, used: Long?, total: Long?) =
  if (used == null || total == null) Stat(stringResource(label), "—")
  else Stat(stringResource(label), short(used, total), stringResource(R.string.device_of, whole(total)))

/** The size without its unit if [total] has the same. Gigabytes stay gigabytes: "0.2 of 8 GB". */
internal fun short(used: Long, total: Long): String {
  val text = formatBytes(used)
  return when {
    text.substringAfter('\u00A0') == formatBytes(total).substringAfter('\u00A0') -> text.substringBefore('\u00A0')
    total >= 1L shl 30 -> String.format(Locale.US, "%.1f", used / (1L shl 30).toDouble())
    else -> text
  }
}

/** "16 GB" for 16.0 GB. */
internal fun whole(bytes: Long): String = formatBytes(bytes).replace(".0\u00A0", "\u00A0")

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
