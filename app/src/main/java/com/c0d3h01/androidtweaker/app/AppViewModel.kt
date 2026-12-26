package com.c0d3h01.androidtweaker.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.data.store.AppSettingsStore
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.engine.TuningEvent
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.access.RootInfo
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** App-wide chrome state: theme, access backend, engine activity and one-shot events. */
@HiltViewModel
class AppViewModel @Inject constructor(
  private val settingsStore: AppSettingsStore,
  private val access: ShellAccess,
  private val tuning: TuningController,
  private val monitor: MonitorLauncher,
  private val updates: com.c0d3h01.androidtweaker.core.update.UpdateManager,
) : ViewModel() {
  /** Null until the first DataStore read, so the splash screen can hold. */
  val settings: StateFlow<AppSettings?> = settingsStore.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)
  val mode: StateFlow<AccessMode> = access.mode
  val rootInfo: StateFlow<RootInfo?> = access.rootInfo
  val engine: StateFlow<EngineActivity> = tuning.state
  val events: SharedFlow<TuningEvent> = tuning.events

  private val mutableConnecting = MutableStateFlow(false)
  val connecting: StateFlow<Boolean> = mutableConnecting.asStateFlow()

  val shizukuRunning: Boolean get() = access.shizukuRunning
  val shizukuInstalled: Boolean get() = access.shizukuInstalled

  private val mutableAccessEvents = MutableSharedFlow<AccessEvent>(extraBufferCapacity = 4)
  val accessEvents: SharedFlow<AccessEvent> = mutableAccessEvents.asSharedFlow()

  init {
    viewModelScope.launch {
      access.restore()
      monitor.startIfEnabled()
      updates.checkIfDue()
    }
  }

  init {
    // Undoing a switch needs the shell, which may connect at any time.
    viewModelScope.launch { access.mode.collect { if (it.hasShell) tuning.resumeFeatures() } }
  }

  /** Also quietly reopens a granted root session that ended (cooldown-limited). */
  fun refreshAccess() {
    viewModelScope.launch { access.restore() }
  }

  fun connectRoot() = connect {
    val info = access.connectRoot()
    mutableAccessEvents.tryEmit(if (info.granted) AccessEvent.RootGranted else AccessEvent.RootDenied(info.error))
  }

  fun connectShizuku() = connect {
    val running = access.shizukuRunning
    val granted = access.connectShizuku()
    if (running) mutableAccessEvents.tryEmit(if (granted) AccessEvent.ShizukuGranted else AccessEvent.ShizukuDenied)
  }

  fun finishGuide() {
    viewModelScope.launch { settingsStore.update { it.copy(onboarded = true) } }
  }

  fun openShizuku() = access.openShizukuManager()

  private fun connect(block: suspend () -> Unit) {
    if (mutableConnecting.value) return
    mutableConnecting.value = true
    viewModelScope.launch {
      try {
        block()
      } finally {
        mutableConnecting.value = false
      }
    }
  }
}

sealed interface AccessEvent {
  data object RootGranted : AccessEvent
  data class RootDenied(val reason: String?) : AccessEvent
  data object ShizukuGranted : AccessEvent
  data object ShizukuDenied : AccessEvent
}
