package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.size
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.c0d3h01.androidtweaker.R

@Composable
fun FeatureInfo(@StringRes title: Int, @StringRes description: Int) {
  var open by rememberSaveable { mutableStateOf(false) }
  IconButton(onClick = { open = true }) {
    Icon(Icons.Outlined.Info, stringResource(R.string.help_about, stringResource(title)), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if (open) AlertDialog(
    onDismissRequest = { open = false },
    title = { Text(stringResource(title)) },
    text = { Text(stringResource(description), Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_ok)) } },
  )
}

private data class GuidePage(
  val icon: ImageVector,
  @param:StringRes val title: Int,
  @param:StringRes val summary: Int,
  @param:StringRes val route: Int,
  val topics: List<Pair<Int, Int>>,
)

private val pages = listOf(
  GuidePage(Icons.Rounded.SpaceDashboard, R.string.guide_home, R.string.guide_home_body, R.string.guide_home_route, listOf(
    R.string.guide_access_title to R.string.guide_access_detail,
    R.string.guide_shortcuts_title to R.string.guide_shortcuts_detail,
  )),
  GuidePage(Icons.Rounded.Tune, R.string.guide_tune, R.string.guide_tune_body, R.string.guide_tune_route, listOf(
    R.string.guide_profiles_title to R.string.guide_profiles_detail,
    R.string.tune_boot_reapply to R.string.guide_reapply_detail,
    R.string.clean_art to R.string.guide_art_detail,
  )),
  GuidePage(Icons.Rounded.BatteryChargingFull, R.string.guide_battery, R.string.guide_battery_body, R.string.guide_battery_route, listOf(
    R.string.battery_tab_usage to R.string.guide_usage_detail,
    R.string.battery_monitor to R.string.guide_history_detail,
    R.string.feat_charging to R.string.help_feat_charging,
  )),
  GuidePage(Icons.Rounded.Equalizer, R.string.guide_monitor, R.string.guide_monitor_body, R.string.guide_monitor_route, listOf(
    R.string.monitor_cpu_usage to R.string.monitor_cpu_help,
    R.string.monitor_comparison to R.string.monitor_comparison_note,
    R.string.logs_title to R.string.guide_logs_detail,
  )),
)

@Composable
fun UserGuide(onClose: () -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  val page = pages[step]
  AlertDialog(
    onDismissRequest = onClose,
    title = {
      Column {
        Text(stringResource(R.string.guide_progress, step + 1, pages.size), style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary)
        LinearProgressIndicator(
          progress = { (step + 1f) / pages.size },
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Icon(page.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
          Text(stringResource(page.title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
      }
    },
    text = {
      key(step) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text(stringResource(page.summary))
          Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium) {
            Text(stringResource(page.route), Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.labelLarge)
          }
          for ((topic, detail) in page.topics) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(stringResource(topic), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
              Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
      }
    },
    confirmButton = {
      FilledTonalButton(onClick = { if (step == pages.lastIndex) onClose() else step++ }) {
        Text(stringResource(if (step == pages.lastIndex) R.string.guide_done else R.string.guide_next))
      }
    },
    dismissButton = {
      Row {
        if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.action_back)) }
        if (step < pages.lastIndex) TextButton(onClick = onClose) { Text(stringResource(R.string.guide_skip)) }
      }
    },
  )
}
