package com.c0d3h01.androidtweaker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.automation.SmartStatus
import com.c0d3h01.androidtweaker.core.automation.SmartSwitching
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.ProfileOverridesStore
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.data.store.TuningStore
import com.c0d3h01.androidtweaker.core.engine.DeviceLedger
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.core.update.UpdateManager
import com.c0d3h01.androidtweaker.core.update.UpdateState
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.domain.device.Warmth
import com.c0d3h01.androidtweaker.domain.device.hottest
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.ProfileStatus
import com.c0d3h01.androidtweaker.domain.update.UpdateInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
  val reading: BatteryReading? = null,
  val estimateMs: Long? = null,
  val snapshot: TelemetrySnapshot? = null,
  val mode: AccessMode = AccessMode.NONE,
  val selection: ProfileSelection = ProfileSelection(),
  val profileStatus: ProfileStatus = ProfileStatus.ACTIVE,
  val engine: EngineActivity = EngineActivity(),
  val update: UpdateInfo? = null,
  val smart: SmartStatus = SmartStatus(),
  /** 0: charging does not stop. */
  val chargeLimit: Int = 0,
) {
  /** The profile of a rule that runs instead of the user's own. */
  val ruleProfile: Profile?
    get() = smart.ruleOver(selection.profile)

  /** What is on the phone now. */
  val runningProfile: Profile?
    get() = ruleProfile ?: selection.profile.takeIf { profileStatus != ProfileStatus.CLEARED }

  /** Null when no sensor answers. */
  val warmth: Warmth?
    get() = Warmth.of(reading?.tempC, snapshot?.thermal?.hottest("CPU"))
}

@HiltViewModel
class HomeViewModel @Inject constructor(
  reader: BatteryReader,
  hardware: HardwareReader,
  history: BatteryHistoryRepository,
  access: ShellAccess,
  selection: ProfileSelectionStore,
  overrides: ProfileOverridesStore,
  tuning: TuningStore,
  ledger: DeviceLedger,
  private val controller: TuningController,
  smart: SmartSwitching,
  updates: UpdateManager,
  @IoDispatcher io: CoroutineDispatcher,
) : ViewModel(), HomeActions {
  private val live = flow<Pair<BatteryReading?, TelemetrySnapshot?>> {
    var snap: TelemetrySnapshot? = null
    var reads = 0
    while (true) {
      val reading = runCatching { reader.read() }.getOrNull()
      // The first look at the hardware can wait for the shell; the battery doesn't need it.
      if (snap == null) emit(reading to null)
      snap = runCatching { hardware.read() }.getOrNull()
      emit(reading to snap)
      delay(BatteryReader.pauseAfter(++reads, 2_500))
    }
  }.flowOn(io)

  private val profile = combine(selection.data, overrides.data) { sel, all ->
    sel to (sel.profile?.let { sel.statusOf(it, all[it], ledger.boot) } ?: ProfileStatus.OFF)
  }

  val state: StateFlow<HomeUiState> = combine(live, history.drain, access.mode, profile, controller.state) { l, drain, mode, (sel, status), engine ->
    val reading = l.first
    HomeUiState(
      reading = reading,
      estimateMs = reading?.let { if (it.isCharging) estimateToFull(it) else estimateRemaining(drain, it) },
      snapshot = l.second,
      mode = mode,
      selection = sel,
      profileStatus = status,
      engine = engine,
    )
  }.combine(smart.status) { s, status -> s.copy(smart = status) }.combine(updates.state) { s, u ->
    s.copy(update = (u as? UpdateState.Available)?.info)
  }.combine(tuning.data) { s, features ->
    s.copy(chargeLimit = features.charging.chargeLimit)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

  override fun apply(profile: Profile) {
    controller.apply(profile)
  }

  override fun run(command: EngineCommand) {
    controller.run(command)
  }

  override fun setChargeLimit(limit: Int) {
    controller.updateFeatures { it.copy(charging = it.charging.copy(chargeLimit = limit)) }
  }
}

interface HomeActions {
  fun apply(profile: Profile)
  fun run(command: EngineCommand)
  fun setChargeLimit(limit: Int)
}
