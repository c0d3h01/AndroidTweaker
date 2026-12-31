package com.c0d3h01.androidtweaker.feature.settings.logs

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.core.engine.TweakEngine
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.feature.settings.SettingsUiState
import com.c0d3h01.androidtweaker.feature.settings.SettingsViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.controls.Pill
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.page.Pad
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.Section
import com.c0d3h01.androidtweaker.ui.components.rows.InfoRow
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Type

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val snap by model.snapshot.collectAsStateWithLifecycle()
  val title = stringResource(R.string.diag_title)
  var crash by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Unit) {
    model.loadDiagnostics()
    crash = model.crashLog()
  }
  DiagnosticsContent(state, snap, crash, onBack, onShare = { model.shareDiagnostics(title) }) {
    model.clearCrashLog()
    crash = null
  }
}

@Composable
internal fun DiagnosticsContent(state: SettingsUiState, snap: TelemetrySnapshot?, crash: String?, onBack: () -> Unit, onShare: () -> Unit, onClearCrash: () -> Unit) {
  val context = LocalContext.current
  val paint = LocalPaint.current
  Page(stringResource(R.string.diag_title), onBack = onBack, actions = { RoundButton(Icons.Share, stringResource(R.string.action_share), onClick = onShare) }) {
    if (crash != null) item(key = "crash") {
      Section(stringResource(R.string.diag_crash), action = stringResource(R.string.diag_crash_clear), onAction = onClearCrash) {
        Text(crash.take(3000), style = Type.code, color = paint.bad)
      }
    }
    item(key = "access") {
      Section(stringResource(R.string.diag_access)) {
        InfoRow(stringResource(R.string.diag_backend), stringResource(state.mode.label))
        state.root?.let { root ->
          InfoRow(stringResource(R.string.diag_root_granted), stringResource(if (root.granted) R.string.diag_yes else R.string.diag_no))
          root.manager?.let { InfoRow(stringResource(R.string.diag_manager), listOfNotNull(it, root.managerVersion).joinToString(" ")) }
          root.selinux?.let { InfoRow("SELinux", it) }
          root.suPath?.let { InfoRow("su", it) }
          root.error?.let { InfoRow(stringResource(R.string.diag_error), it, color = paint.bad) }
        }
      }
    }
    item(key = "engine") {
      Section(stringResource(R.string.diag_engine)) {
        InfoRow(stringResource(R.string.settings_engine), TweakEngine.ENGINE_VERSION)
        InfoRow(stringResource(R.string.diag_profile), state.selection.profile?.let { stringResource(it.label) } ?: "—")
        InfoRow(stringResource(R.string.tune_boot_reapply), stringResource(if (state.selection.reapplyOnBoot) R.string.state_on else R.string.state_off))
        state.engine.lastResult?.let { last ->
          Pad {
            Pill(stringResource(R.string.diag_last, last.exitCode, TimeText.clock(context, last.at)), if (last.ok) paint.mode.fill else paint.bad)
            Text(last.output.takeLast(1200).ifBlank { "—" }, Modifier.padding(top = 8.dp), style = Type.code, color = paint.ink2)
          }
        }
      }
    }
    snap?.device?.let { device ->
      item(key = "device") {
        Section(stringResource(R.string.device_about)) {
          InfoRow(stringResource(R.string.diag_model), "${device.manufacturer.orEmpty()} ${device.model}".trim())
          InfoRow(stringResource(R.string.device_android), "${device.android}, API ${device.sdk}")
          InfoRow(stringResource(R.string.device_soc), device.soc ?: "—")
          InfoRow(stringResource(R.string.device_kernel), device.kernel ?: "—")
          InfoRow(stringResource(R.string.diag_thermal_zones), "${snap.thermal.size}")
        }
      }
    }
  }
}
