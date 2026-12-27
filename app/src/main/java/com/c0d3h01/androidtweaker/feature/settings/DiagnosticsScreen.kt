package com.c0d3h01.androidtweaker.feature.settings

import com.c0d3h01.androidtweaker.ui.components.HeaderAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.core.common.TimeText
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.InfoRow
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SectionHeader
import com.c0d3h01.androidtweaker.ui.components.Skeleton
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout
import androidx.compose.ui.platform.LocalContext

@Composable
fun DiagnosticsScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.state.collectAsStateWithLifecycle()
  val snap by model.snapshot.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val signals = LocalSignals.current
  val title = stringResource(R.string.diag_title)
  var crash by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(Unit) {
    model.loadDiagnostics()
    crash = model.crashLog()
  }

  ScreenScaffold(
    title = title,
    onBack = onBack,
    onRefresh = model::loadDiagnostics,
    actions = { IconButton(onClick = { model.shareDiagnostics(title) }) { Icon(Icons.Rounded.Share, stringResource(R.string.action_share)) } },
  ) {
    crash?.let { text ->
      item {
        SectionHeader(stringResource(R.string.diag_crash)) {
          HeaderAction(stringResource(R.string.diag_crash_clear)) { model.clearCrashLog(); crash = null }
        }
        AppCard(container = MaterialTheme.colorScheme.errorContainer) {
          Text(text.take(3000), style = Readout.code, color = MaterialTheme.colorScheme.onErrorContainer)
        }
      }
    }
    item {
      SectionHeader(stringResource(R.string.diag_access))
      AppCard {
        InfoRow(stringResource(R.string.diag_backend), stringResource(state.mode.label), valueColor = if (state.mode.isRoot) signals.good else MaterialTheme.colorScheme.onSurface)
        val root = state.root
        if (root == null) Skeleton() else {
          InfoRow(stringResource(R.string.diag_root_granted), if (root.granted) "yes" else "no")
          root.manager?.let { InfoRow(stringResource(R.string.diag_manager), listOfNotNull(it, root.managerVersion).joinToString(" ")) }
          root.selinux?.let { InfoRow("SELinux", it) }
          root.suPath?.let { InfoRow("su", it) }
          root.error?.let { InfoRow(stringResource(R.string.diag_error), it, valueColor = signals.bad) }
        }
      }
    }
    item {
      SectionHeader(stringResource(R.string.diag_engine))
      AppCard {
        InfoRow(stringResource(R.string.settings_engine), com.c0d3h01.androidtweaker.core.engine.TweakEngine.ENGINE_VERSION)
        InfoRow(stringResource(R.string.diag_path), model.enginePath)
        InfoRow(stringResource(R.string.diag_profile), state.selection.profile?.let { stringResource(it.label) } ?: "—")
        InfoRow(stringResource(R.string.tune_boot_reapply), if (state.selection.reapplyOnBoot) "on" else "off")
        val last = state.engine.lastResult
        if (last != null) {
          VSpace(8.dp)
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill("${state.engine.lastCommand}, exit ${last.exitCode}, ${TimeText.clock(context, last.at)}", if (last.ok) signals.good else signals.bad)
            Text(last.output.takeLast(1200).ifBlank { "—" }, style = Readout.code, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
    item {
      SectionHeader(stringResource(R.string.device_about))
      AppCard {
        val d = snap?.device
        if (d == null) Skeleton() else {
          InfoRow(stringResource(R.string.diag_model), "${d.manufacturer.orEmpty()} ${d.model}")
          InfoRow(stringResource(R.string.device_android), "${d.android}, API ${d.sdk}")
          InfoRow(stringResource(R.string.device_soc), d.soc ?: "—")
          InfoRow(stringResource(R.string.device_kernel), d.kernel ?: "—")
          snap?.cpu?.clusters?.forEach { InfoRow("CPU ${it.label}", "${it.cores.size}, ${it.governor ?: "—"}") }
          snap?.gpu?.let { InfoRow(stringResource(R.string.device_gpu), it.model ?: "—") }
          InfoRow(stringResource(R.string.diag_thermal_zones), "${snap?.thermal?.size ?: 0}")
        }
      }
    }
  }
}
