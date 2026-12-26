package com.c0d3h01.androidtweaker.feature.tune

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.automation.ChargingAutomation
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.platform.AppCatalog
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TuneUiState(
  val mode: AccessMode = AccessMode.NONE,
  val selection: ProfileSelection = ProfileSelection(),
  val overrides: ProfileOverrides = ProfileOverrides(),
  val features: TuningSettings = TuningSettings(),
  val engine: EngineActivity = EngineActivity(),
  val auto: AutoProfileSettings = AutoProfileSettings(),
  val smart: SmartStatus = SmartStatus(),
  val boot: Int = 0,
  val charging: ChargingStatus = ChargingStatus.IDLE,
) {
  fun statusOf(profile: Profile): ProfileStatus = selection.statusOf(profile, overrides[profile], boot)
}

@HiltViewModel
class TuneViewModel @Inject constructor(
  @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
  access: ShellAccess,
  private val selectionStore: ProfileSelectionStore,
  overridesStore: ProfileOverridesStore,
  tuningStore: TuningStore,
  private val controller: TuningController,
  private val catalog: AppCatalog,
  autoStore: AutoProfileStore,
  smart: SmartSwitching,
  charging: ChargingAutomation,
  private val usage: UsageReader,
  ledger: DeviceLedger,
) : ViewModel(), TuneActions {
  private val base = combine(
    access.mode, selectionStore.data, overridesStore.data, tuningStore.data, controller.state,
  ) { mode, selection, overrides, features, engine -> TuneUiState(mode, selection, overrides, features, engine, boot = ledger.boot) }

  val state: StateFlow<TuneUiState> = combine(base, autoStore.data, smart.status, charging.status) { s, auto, status, charge -> s.copy(auto = auto, smart = status, charging = charge) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TuneUiState())

  private val mutableApps = MutableStateFlow<List<InstalledApp>?>(null)
  val apps: StateFlow<List<InstalledApp>?> = mutableApps.asStateFlow()

  override fun apply(profile: Profile) {
    controller.apply(profile)
  }

  override fun run(command: EngineCommand) {
    controller.run(command)
  }

  override fun cancelCompile() = controller.cancelCompile()

  override fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings) {
    controller.updateProfile(profile, change)
  }

  override fun updateFeatures(change: (TuningSettings) -> TuningSettings) {
    controller.updateFeatures(change)
  }

  override fun updateSmart(change: (AutoProfileSettings) -> AutoProfileSettings) {
    controller.updateSmartSwitching(change)
  }

  override fun openUsageAccess() {
    // Some builds have no per-app page; fall back to the list of apps.
    runCatching { appContext.startActivity(usage.settingsIntent()) }.onFailure {
      runCatching {
        appContext.startActivity(
          android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
      }
    }
  }

  override fun setBootReapply(enabled: Boolean) {
    viewModelScope.launch {
      selectionStore.update { if (enabled && it.accessMode != AccessMode.ROOT) it else it.copy(reapplyOnBoot = enabled) }
    }
  }

  /** Reloads on every open so packages visible only through a shell appear once one is connected. */
  override fun loadApps() {
    viewModelScope.launch { mutableApps.value = catalog.installed() }
  }

  override fun icon(packageName: String): android.graphics.drawable.Drawable? = catalog.icon(packageName)
}

interface TuneActions {
  fun apply(profile: Profile)
  fun run(command: EngineCommand)
  fun cancelCompile()
  fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings)
  fun updateFeatures(change: (TuningSettings) -> TuningSettings)
  fun setBootReapply(enabled: Boolean)
  fun updateSmart(change: (AutoProfileSettings) -> AutoProfileSettings)
  fun openUsageAccess()
  fun loadApps()
  fun icon(packageName: String): android.graphics.drawable.Drawable?
}
