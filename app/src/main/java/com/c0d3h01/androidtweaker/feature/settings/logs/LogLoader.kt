package com.c0d3h01.androidtweaker.feature.settings.logs

import com.c0d3h01.androidtweaker.domain.logs.LogResult
import com.c0d3h01.androidtweaker.domain.logs.LogSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LogState(val result: LogResult? = null, val loading: Boolean = false)

/** Loads one log at a time: a newer request replaces the one that is still running. */
class LogLoader(private val scope: CoroutineScope, private val read: suspend (LogSource) -> LogResult) {
  private val mutableState = MutableStateFlow(LogState())
  val state: StateFlow<LogState> = mutableState.asStateFlow()
  private var job: Job? = null

  fun load(source: LogSource) {
    job?.cancel()
    // Lines of another log must not show under this one's name.
    mutableState.value = LogState(mutableState.value.result?.takeIf { it.source == source }, loading = true)
    job = scope.launch { mutableState.value = LogState(read(source)) }
  }
}
