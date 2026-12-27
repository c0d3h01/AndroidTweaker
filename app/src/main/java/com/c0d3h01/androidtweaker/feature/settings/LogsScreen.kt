package com.c0d3h01.androidtweaker.feature.settings

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.content.ClipData
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.app.LocalShowAccess
import com.c0d3h01.androidtweaker.domain.logs.LogLevel
import com.c0d3h01.androidtweaker.domain.logs.LogLine
import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.ui.components.AppCard
import com.c0d3h01.androidtweaker.ui.components.ChoiceChips
import com.c0d3h01.androidtweaker.ui.components.EmptyState
import com.c0d3h01.androidtweaker.ui.components.ScreenScaffold
import com.c0d3h01.androidtweaker.ui.components.SegmentedControl
import com.c0d3h01.androidtweaker.ui.components.rememberHaptic
import com.c0d3h01.androidtweaker.ui.text.label
import com.c0d3h01.androidtweaker.ui.theme.LocalSignals
import com.c0d3h01.androidtweaker.ui.theme.Readout

private enum class LevelFilter { ALL, ISSUES, ERRORS }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LogsScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.log.collectAsStateWithLifecycle()
  val log = state.result
  val loading = state.loading
  var source by rememberSaveable { mutableStateOf(LogSource.TWEAKS) }
  var filter by rememberSaveable { mutableStateOf(LevelFilter.ALL) }
  var query by rememberSaveable { mutableStateOf("") }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val haptic = rememberHaptic()
  val resources = LocalResources.current
  val showAccess = LocalShowAccess.current
  LaunchedEffect(source) { model.loadLog(source) }

  val lines = remember(log, filter, query) { (log as? LogResult.Lines)?.lines.orEmpty().filter { line ->
    when (filter) {
      LevelFilter.ALL -> true
      LevelFilter.ISSUES -> line.level == LogLevel.ERROR || line.level == LogLevel.WARN
      LevelFilter.ERRORS -> line.level == LogLevel.ERROR
    } && (query.isBlank() || line.text.contains(query, ignoreCase = true))
  } }
  val title = stringResource(source.label)

  ScreenScaffold(
    title = stringResource(R.string.logs_title),
    onBack = onBack,
    refreshing = loading,
    onRefresh = { model.loadLog(source) },
    actions = {
      IconButton(onClick = { model.loadLog(source) }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.action_refresh)) }
      IconButton(onClick = { model.shareLog(title, lines.map { it.text }) }, enabled = lines.isNotEmpty()) { Icon(Icons.Rounded.Share, stringResource(R.string.action_share)) }
      if (source == LogSource.TWEAKS) IconButton(onClick = model::clearEngineLog) { Icon(Icons.Outlined.DeleteSweep, stringResource(R.string.action_clear)) }
    },
  ) {
    if (log is LogResult.Lines) item(key = "count") { com.c0d3h01.androidtweaker.ui.components.Caption(stringResource(R.string.logs_count, lines.size)) }
    item(key = "source") { SegmentedControl(LogSource.entries.map { stringResource(it.label) }, source.ordinal, { source = LogSource.entries[it] }) }
    item(key = "filter") {
      ChoiceChips(LevelFilter.entries, filter, {
        resources.getString(
          when (it) {
            LevelFilter.ALL -> R.string.logs_all
            LevelFilter.ISSUES -> R.string.logs_issues
            LevelFilter.ERRORS -> R.string.logs_errors
          },
        )
      }, { filter = it }, inset = 4.dp)
    }
    item(key = "search") {
      OutlinedTextField(
        query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
        leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text(stringResource(R.string.action_search)) },
      )
    }
    if (loading) item(key = "progress") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
    when (val result = log) {
      is LogResult.Missing -> item { AppCard { EmptyState(Icons.AutoMirrored.Rounded.TextSnippet, stringResource(R.string.logs_missing), body = stringResource(R.string.logs_missing_body)) } }
      is LogResult.Failed -> item {
        AppCard {
          EmptyState(
            Icons.AutoMirrored.Rounded.TextSnippet, stringResource(R.string.logs_unavailable),
            body = result.reason.ifBlank { stringResource(R.string.logs_needs_shell) },
            action = stringResource(R.string.access_connect), onAction = showAccess,
          )
        }
      }
      is LogResult.Lines -> if (lines.isEmpty()) {
        item { AppCard { EmptyState(Icons.AutoMirrored.Rounded.TextSnippet, stringResource(R.string.logs_empty)) } }
      } else {
        items(lines.takeLast(400).reversed(), key = null) { line ->
          LogRow(line, Modifier.combinedClickable(onClick = {}, onLongClick = {
            haptic(HapticFeedbackType.LongPress)
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("log", line.text))) }
          }))
        }
      }
      null -> Unit
    }
  }
}

@Composable
private fun LogRow(line: LogLine, modifier: Modifier) {
  val s = LocalSignals.current
  val color = when (line.level) {
    LogLevel.ERROR -> s.bad
    LogLevel.WARN -> s.warn
    LogLevel.OK -> s.good
    LogLevel.INFO -> Color.Transparent
  }
  Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 2.dp)) {
    androidx.compose.foundation.Canvas(Modifier.width(3.dp).fillMaxHeight()) { drawRect(color) }
    Text(line.text, style = Readout.code, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 8.dp))
  }
}
