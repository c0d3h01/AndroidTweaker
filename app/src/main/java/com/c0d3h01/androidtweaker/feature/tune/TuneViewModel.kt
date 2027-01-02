package com.c0d3h01.androidtweaker.feature.tune

import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.automation.ChargingAutomation
import com.c0d3h01.androidtweaker.core.automation.ChargingStatus
import com.c0d3h01.androidtweaker.core.automation.SleepAutomation
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.AutoProfileStore
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.data.store.DetectionStore
import com.c0d3h01.androidtweaker.core.data.store.LiveSettingsStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.SleepStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.live.WidgetPainter
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.platform.AppCatalog
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.scripts.ScriptLibrary
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.device.ThermalZone
import com.c0d3h01.androidtweaker.domain.engine.AppMode
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.FoundApp
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileOverrides
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSettings
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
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
  /** What this phone's CPU offers; empty until it can be read. */
  val governors: List<String> = emptyList(),
  /** Read only while a page shows them. */
  val reading: BatteryReading? = null,
  val estimateMs: Long? = null,
  val thermal: List<ThermalZone> = emptyList(),
  /** How many scripts the user wrote, imported or edited. */
  val scripts: Int = 0,
  /** Whether live values are on the screen. */
  val overlay: Boolean = false,
  /** What Android says about the apps under App modes, by package. Read only while that page shows it. */
  val appModes: Map<String, AppMode> = emptyMap(),
  /** What detection found out about apps, by package. */
  val detected: Map<String, FoundApp> = emptyMap(),
  val widgets: Int = 0,
  val alerts: BatterySettings = BatterySettings(),
  val sleep: Sleeping = Sleeping(),
  /** Whether Android tells how the apps are used. */
  val usageAccess: Boolean = true,
) {
  fun statusOf(profile: Profile): ProfileStatus = selection.statusOf(profile, overrides[profile], boot)
}

@HiltViewModel
class TuneViewModel @Inject constructor(
  private val access: ShellAccess,
  private val selectionStore: ProfileSelectionStore,
  overridesStore: ProfileOverridesStore,
  private val controller: TuningController,
  private val tuning: TuningStore,
  private val catalog: AppCatalog,
  autoStore: AutoProfileStore,
  private val smart: SmartSwitching,
  charging: ChargingAutomation,
  private val usage: UsageReader,
  ledger: DeviceLedger,
  private val battery: BatteryReader,
  private val history: BatteryHistoryRepository,
  private val hardware: HardwareReader,
  private val library: ScriptLibrary,
  live: LiveSettingsStore,
  detection: DetectionStore,
  private val painter: WidgetPainter,
  private val batterySettings: BatterySettingsStore,
  sleepStore: SleepStore,
  private val sleep: SleepAutomation,
  private val monitor: MonitorLauncher,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel(), TuneActions {
  private val appModes = MutableStateFlow<Map<String, AppMode>>(emptyMap())
  private val widgets = MutableStateFlow(painter.placed().size)
  private val usageAccess = MutableStateFlow(true)

  private val base = combine(
    access.mode, selectionStore.data, overridesStore.data, tuning.data, controller.state,
  ) { mode, selection, overrides, features, engine -> TuneUiState(mode, selection, overrides, features, engine, boot = ledger.boot) }

  val state: StateFlow<TuneUiState> = combine(
    base, autoStore.data, smart.status, charging.status, access.mode.map { hardware.governors() }.onStart { emit(emptyList()) },
  ) { s, auto, status, charge, governors -> s.copy(auto = auto, smart = status, charging = charge, governors = governors) }
    .combine(library.shelf) { s, shelf -> s.copy(scripts = shelf?.foreign ?: 0) }
    .combine(live.data) { s, live -> s.copy(overlay = live.overlay) }
    .combine(detection.data) { s, known -> s.copy(detected = known.found(System.currentTimeMillis())) }
    .combine(appModes) { s, modes -> s.copy(appModes = modes) }
    .combine(combine(widgets, batterySettings.data, ::Pair)) { s, (widgets, alerts) -> s.copy(widgets = widgets, alerts = alerts) }
    .combine(combine(sleepStore.data, usageAccess, ::Pair)) { s, (sleeping, usage) -> s.copy(sleep = sleeping, usageAccess = usage) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TuneUiState(mode = access.mode.value))

  init {
    viewModelScope.launch { library.refresh() }
  }

  /** The user may come back from the home screen. */
  fun refreshWidgets() {
    widgets.value = painter.placed().size
  }

  /** The user may come back from Android's settings. */
  fun refreshUsageAccess() {
    usageAccess.value = usage.hasAccess()
  }

  /** [state] with the battery and temperatures a page shows, for as long as it is collected. */
  fun live(category: FeatureCategory): Flow<TuneUiState> {
    if (category != FeatureCategory.CHARGING && category != FeatureCategory.HEAT) return state
    val readings = flow<Pair<BatteryReading?, List<ThermalZone>>> {
      while (true) {
        emit(runCatching { battery.read() }.getOrNull() to if (category == FeatureCategory.HEAT) temperatures() else emptyList())
        delay(2_500)
      }
    }.flowOn(io)
    return combine(state, readings.onStart { emit(null to emptyList()) }, history.drain.onStart { emit(DrainRates()) }) { s, (reading, thermal), drain ->
      val estimate = reading?.let { if (it.isCharging) estimateToFull(it) else estimateRemaining(drain, it) }
      s.copy(reading = reading, estimateMs = estimate, thermal = thermal)
    }
  }

  private suspend fun temperatures(): List<ThermalZone> = try {
    hardware.read().thermal
  } catch (e: CancellationException) {
    throw e
  } catch (_: Exception) {
    emptyList()
  }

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

  override fun updateAlerts(on: Boolean, change: (BatterySettings) -> BatterySettings) {
    viewModelScope.launch {
      batterySettings.update { change(it).sanitized() }
      if (on) monitor.enable()
    }
  }

  override fun openUsageAccess() {
    viewModelScope.launch {
      if (usage.request(access)) {
        smart.usageGranted()
        refreshUsageAccess()
      }
    }
  }

  override fun setAppSleep(on: Boolean) {
    viewModelScope.launch {
      sleep.enable(on)
      if (on) monitor.enable()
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

  override fun loadAppModes() {
    viewModelScope.launch {
      val result = controller.appModes()
      appModes.value = if (result?.ok == true) AppMode.parse(result.output, tuning.current()) else emptyMap()
    }
  }

  override fun icon(packageName: String): Drawable? = catalog.icon(packageName)
}

interface TuneActions {
  fun apply(profile: Profile)
  fun run(command: EngineCommand)
  fun cancelCompile()
  fun updateProfile(profile: Profile, change: (ProfileSettings) -> ProfileSettings)
  fun updateFeatures(change: (TuningSettings) -> TuningSettings)
  fun setBootReapply(enabled: Boolean)
  fun updateSmart(change: (AutoProfileSettings) -> AutoProfileSettings)
  /** The alerts that every phone has, instead of the rules that need root. [on] starts the monitor that gives them. */
  fun updateAlerts(on: Boolean, change: (BatterySettings) -> BatterySettings)
  fun openUsageAccess()
  /** Puts apps that drain the battery to sleep without asking. */
  fun setAppSleep(on: Boolean)
  fun loadApps()
  fun loadAppModes()
  fun icon(packageName: String): Drawable?
}
