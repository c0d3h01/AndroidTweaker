package com.c0d3h01.androidtweaker.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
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
    Icon(Icons.Outlined.Info, stringResource(R.string.help_about, stringResource(title)))
  }
  if (open) AlertDialog(
    onDismissRequest = { open = false },
    title = { Text(stringResource(title)) },
    text = { Text(stringResource(description), Modifier.verticalScroll(rememberScrollState())) },
    confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_ok)) } },
  )
}

private val pages = listOf(
  R.string.guide_home to R.string.guide_home_body,
  R.string.guide_tune to R.string.guide_tune_body,
  R.string.guide_battery to R.string.guide_battery_body,
  R.string.guide_monitor to R.string.guide_monitor_body,
)

@Composable
fun UserGuide(onClose: () -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  val (title, body) = pages[step]
  AlertDialog(
    onDismissRequest = onClose,
    title = {
      Column {
        Text(stringResource(R.string.guide_progress, step + 1, pages.size), style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary)
        Text(stringResource(title))
      }
    },
    text = { Text(stringResource(body), Modifier.verticalScroll(rememberScrollState())) },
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
