package com.c0d3h01.androidtweaker.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.ui.components.AppCard
import androidx.compose.foundation.layout.heightIn
import com.c0d3h01.androidtweaker.ui.components.BusyIndicator
import com.c0d3h01.androidtweaker.ui.components.ShapedIcon
import com.c0d3h01.androidtweaker.ui.components.Silhouette
import com.c0d3h01.androidtweaker.ui.components.StatusPill
import com.c0d3h01.androidtweaker.ui.components.VSpace
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals

/** The access level in a title bar. Opens the sheet. */
@Composable
fun AccessAction(mode: AccessMode) {
  TextButton(onClick = LocalShowAccess.current, contentPadding = PaddingValues(horizontal = 8.dp)) {
    Text(
      stringResource(mode.label), style = MaterialTheme.typography.bodySmallEmphasized,
      color = if (mode.hasShell) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
    )
  }
}

/** Explains the two privileged backends and connects either in place. */
@Composable
fun AccessSheet(
  mode: AccessMode,
  connecting: Boolean,
  shizukuRunning: Boolean,
  shizukuInstalled: Boolean,
  onRoot: () -> Unit,
  onShizuku: () -> Unit,
  onOpenShizuku: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
      .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.access_title), Modifier.weight(1f), style = MaterialTheme.typography.headlineMediumEmphasized)
        IconButton(onClick = onDismiss) {
          Icon(Icons.Rounded.Close, contentDescription = stringResource(android.R.string.cancel))
        }
      }
      VSpace(4.dp)
      Text(stringResource(R.string.access_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      VSpace(12.dp)
      AnimatedContent(mode, label = "accessState") { current ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(stringResource(R.string.access_current), style = MaterialTheme.typography.labelLarge)
          StatusPill(
            stringResource(current.label),
            if (current.isRoot) LocalSignals.current.good else if (current.hasShell) LocalSignals.current.info else MaterialTheme.colorScheme.error,
            dot = current.hasShell,
          )
        }
      }
      VSpace(16.dp)
      AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(
            Icons.Rounded.AdminPanelSettings, shape = Silhouette.Clover, size = 52.dp,
            container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(R.string.access_root_title), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(stringResource(R.string.access_root_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        VSpace(12.dp)
        if (mode == AccessMode.ROOT) {
          Connected()
        } else {
          Button(onClick = onRoot, enabled = !connecting, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            if (connecting) BusyIndicator(color = MaterialTheme.colorScheme.onPrimary) else Text(stringResource(R.string.access_connect_root))
          }
        }
      }
      VSpace(12.dp)
      AppCard(container = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.extraLarge) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          ShapedIcon(
            Icons.Rounded.Terminal, shape = Silhouette.Gem, size = 52.dp,
            container = MaterialTheme.colorScheme.tertiaryContainer, content = MaterialTheme.colorScheme.onTertiaryContainer,
          )
          Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(stringResource(R.string.access_shizuku_title), style = MaterialTheme.typography.titleMediumEmphasized)
            Text(stringResource(R.string.access_shizuku_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        VSpace(12.dp)
        when {
          mode == AccessMode.SHIZUKU || mode == AccessMode.SHIZUKU_ROOT -> Connected()
          shizukuRunning -> FilledTonalButton(onClick = onShizuku, enabled = !connecting, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.access_grant_shizuku))
          }
          else -> FilledTonalButton(onClick = onOpenShizuku, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (shizukuInstalled) R.string.access_start_shizuku else R.string.access_get_shizuku))
          }
        }
      }
    }
  }
}

@Composable
private fun Connected() {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Icon(Icons.Rounded.CheckCircle, null, tint = LocalSignals.current.good)
    Text(stringResource(R.string.access_connected), style = MaterialTheme.typography.labelLarge, color = LocalSignals.current.good)
  }
}
