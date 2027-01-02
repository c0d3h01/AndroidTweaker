package com.c0d3h01.androidtweaker.feature.tune.sleep

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.automation.JudgedApp
import com.c0d3h01.androidtweaker.core.automation.SleepAutomation
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.store.SleepStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.platform.AppCatalog
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.core.platform.Keep
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.SleepJudged
import com.c0d3h01.androidtweaker.domain.tuning.Sleeper
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One app on the page, and why it is where it is. */
data class SleepRow(
  val app: InstalledApp,
  val judged: SleepJudged,
  val sleeper: Sleeper? = null,
  /** Why the phone needs it awake. */
  val keep: Keep? = null,
  /** The user keeps it awake under Standby. */
  val chosen: Boolean = false,
  /** The user woke it here. */
  val woken: Boolean = false,
)

data class SleepUiState(
  val mode: AccessMode = AccessMode.NONE,
  /** Null while they are read. */
  val rows: List<SleepRow>? = null,
  /** Whether what the apps use was measured at least once in the last day. */
  val measured: Boolean = false,
  val busy: String? = null,
)

@HiltViewModel
class SleepViewModel @Inject constructor(
  private val sleep: SleepAutomation,
  store: SleepStore,
  tuning: TuningStore,
  private val catalog: AppCatalog,
  access: ShellAccess,
  private val controller: TuningController,
  private val monitor: MonitorLauncher,
  @IoDispatcher io: CoroutineDispatcher,
) : ViewModel(), SleepActions {
  private val busy = MutableStateFlow<String?>(null)
  private val installed = MutableStateFlow<Map<String, InstalledApp>?>(null)

  private val rows = combine(installed, store.data, tuning.data.map { it.dozeWhitelist }) { apps, state, chosen ->
    if (apps == null) null else state to sleep.judged().mapNotNull { row(it, apps, state, chosen) }.sortedBy { it.app.label.lowercase() }
  }.flowOn(io)

  val state: StateFlow<SleepUiState> = combine(access.mode, rows, busy) { mode, found, busy ->
    SleepUiState(mode, found?.second, found?.first?.periods?.isNotEmpty() == true, busy)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SleepUiState(mode = access.mode.value))

  init {
    viewModelScope.launch { installed.value = catalog.installed().associateBy { it.packageName } }
  }

  private fun row(judged: JudgedApp, apps: Map<String, InstalledApp>, state: Sleeping, chosen: Set<String>): SleepRow? {
    val name = judged.habit.packageName
    return SleepRow(apps[name] ?: return null, judged.judged, state.asleep[name], judged.habit.keep, name in chosen, name in state.awake)
  }

  override fun sleep(packageName: String) = set(packageName) { EngineCommand.Sleep(it) }
  override fun deepSleep(packageName: String) = set(packageName) { EngineCommand.DeepSleep(it) }
  override fun wake(packageName: String) = set(packageName) { EngineCommand.Wake(it) }
  override fun icon(packageName: String): Drawable? = catalog.icon(packageName)

  private fun set(packageName: String, command: (List<String>) -> EngineCommand) {
    if (!busy.compareAndSet(null, packageName)) return
    viewModelScope.launch {
      try {
        val done = sleep.set(packageName, command)
        when {
          done == null -> controller.refuse(TuningEvent.Reason.NO_SHELL)
          // The row moves to its new group, which says enough.
          !done.second.ok -> controller.tell(done.first, done.second)
          // The monitor repeats the sleep, because a notification can end it.
          done.first is EngineCommand.Sleep -> monitor.enable()
        }
      } finally {
        busy.value = null
      }
    }
  }
}

interface SleepActions {
  fun sleep(packageName: String)
  fun deepSleep(packageName: String)
  fun wake(packageName: String)
  fun icon(packageName: String): Drawable?
}
