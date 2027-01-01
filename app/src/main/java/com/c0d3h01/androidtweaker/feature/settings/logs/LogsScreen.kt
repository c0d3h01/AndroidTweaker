package com.c0d3h01.androidtweaker.feature.settings.logs

import android.content.ClipData
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.logs.LogLevel
import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import com.c0d3h01.androidtweaker.feature.settings.SettingsViewModel
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalShowAccess
import com.c0d3h01.androidtweaker.ui.components.Need
import com.c0d3h01.androidtweaker.ui.components.controls.Chips
import com.c0d3h01.androidtweaker.ui.components.controls.RoundButton
import com.c0d3h01.androidtweaker.ui.components.controls.SearchField
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.page.Foot
import com.c0d3h01.androidtweaker.ui.components.page.Page
import com.c0d3h01.androidtweaker.ui.components.page.PageTabs
import com.c0d3h01.androidtweaker.ui.components.page.pageEnd
import com.c0d3h01.androidtweaker.ui.components.rows.EmptyState
import com.c0d3h01.androidtweaker.ui.components.rows.LogText
import com.c0d3h01.androidtweaker.ui.text.label
import kotlinx.coroutines.launch

private enum class LevelFilter(val label: Int) { ALL(R.string.logs_all), ISSUES(R.string.logs_issues), ERRORS(R.string.logs_errors) }

@Composable
fun LogsScreen(onBack: () -> Unit, model: SettingsViewModel = hiltViewModel()) {
  val state by model.log.collectAsStateWithLifecycle()
  LogsContent(state, onBack, model::loadLog, model::shareLog, model::clearEngineLog)
}

@Composable
internal fun LogsContent(state: LogState, onBack: () -> Unit, onLoad: (LogSource) -> Unit, onShare: (String, List<String>) -> Unit, onClear: () -> Unit) {
  val log = state.result
  var source by rememberSaveable { mutableStateOf(LogSource.TWEAKS) }
  var filter by rememberSaveable { mutableStateOf(LevelFilter.ALL) }
  var query by rememberSaveable { mutableStateOf("") }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val haptic = rememberHaptic()
  val showAccess = LocalShowAccess.current
  LaunchedEffect(source) { onLoad(source) }

  val lines = remember(log, filter, query) { (log as? LogResult.Lines)?.lines.orEmpty().filter { line ->
    when (filter) {
      LevelFilter.ALL -> true
      LevelFilter.ISSUES -> line.level == LogLevel.ERROR || line.level == LogLevel.WARN
      LevelFilter.ERRORS -> line.level == LogLevel.ERROR
    } && (query.isBlank() || line.text.contains(query, ignoreCase = true))
  } }
  val title = stringResource(source.label)
  val more = rememberPicker(listOfNotNull(R.string.logs_share, R.string.logs_clear.takeIf { source == LogSource.TWEAKS }), null, { stringResource(it) }) { picked ->
    if (picked == R.string.logs_share) onShare(title, lines.map { it.text }) else onClear()
  }

  Page(
    stringResource(R.string.logs_title), onBack = onBack,
    actions = {
      if (state.loading) Box(Modifier.height(44.dp), contentAlignment = Alignment.Center) { Spinner() }
      else RoundButton(Icons.Refresh, stringResource(R.string.action_refresh)) { onLoad(source) }
      RoundButton(Icons.More, stringResource(R.string.battery_more), more.anchor(lines.isNotEmpty()), enabled = lines.isNotEmpty()) { more.open = true }
    },
  ) {
    item(key = "tabs") { PageTabs(LogSource.entries.map { stringResource(it.label) }, source.ordinal) { source = LogSource.entries[it] } }
    when (log) {
      is LogResult.Missing -> item(key = "missing") { EmptyState(Icons.File, stringResource(R.string.logs_missing), stringResource(R.string.logs_missing_body)) }
      is LogResult.Failed -> item(key = "failed") {
        EmptyState(
          Icons.Lock, stringResource(R.string.logs_unavailable), log.reason.ifBlank { stringResource(R.string.logs_needs_shell) },
          stringResource(R.string.access_connect), { showAccess(Need.SHELL) },
        )
      }
      is LogResult.Lines -> {
        item(key = "search") { SearchField(query, stringResource(R.string.search_log)) { query = it } }
        item(key = "filter") {
          Chips(stringResource(R.string.logs_show), LevelFilter.entries, filter, { stringResource(it.label) }, { filter = it })
          Foot(stringResource(R.string.logs_count, lines.size), Modifier.padding(bottom = 6.dp))
        }
        if (lines.isEmpty()) item(key = "none") { EmptyState(Icons.Search, stringResource(R.string.logs_empty)) }
        items(lines.takeLast(400).reversed(), key = null) { line ->
          LogText(
            line,
            Modifier.fillMaxWidth().combinedClickable(interactionSource = null, indication = null, onClick = {}, onLongClick = {
              haptic(HapticFeedbackType.LongPress)
              scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("log", line.text))) }
            }),
          )
        }
        pageEnd()
      }
      null -> Unit
    }
  }
}
