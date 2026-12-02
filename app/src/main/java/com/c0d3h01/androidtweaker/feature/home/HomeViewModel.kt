package com.c0d3h01.androidtweaker.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.ProfileSelectionStore
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.engine.TuningController
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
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
  val cpuTrend: List<Float> = emptyList(),
  val mode: AccessMode = AccessMode.NONE,
  val selection: ProfileSelection = ProfileSelection(),
  val engine: EngineActivity = EngineActivity(),
  val update: com.c0d3h01.androidtweaker.domain.update.UpdateInfo? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
  reader: BatteryReader,
  hardware: HardwareReader,
  history: BatteryHistoryRepository,
  access: ShellAccess,
  selection: ProfileSelectionStore,
  private val controller: TuningController,
  updates: com.c0d3h01.androidtweaker.core.update.UpdateManager,
  @IoDispatcher io: CoroutineDispatcher,
) : ViewModel(), HomeActions {
  private val live = flow {
    val trend = ArrayDeque<Float>()
    while (true) {
      val reading = runCatching { reader.read() }.getOrNull()
      val snap = runCatching { hardware.read() }.getOrNull()
      snap?.cpu?.averageLoad?.let {
        trend.addLast(it)
        if (trend.size > 30) trend.removeFirst()
      }
      emit(Triple(reading, snap, trend.toList()))
      delay(2_500)
    }
  }.flowOn(io)

  val state: StateFlow<HomeUiState> = combine(live, history.samples, access.mode, selection.data, controller.state) { l, samples, mode, sel, engine ->
    val reading = l.first
    HomeUiState(
      reading = reading,
      estimateMs = reading?.let { if (it.isCharging) estimateToFull(it) else estimateRemaining(samples, it, System.currentTimeMillis()) },
      snapshot = l.second,
      cpuTrend = l.third,
      mode = mode,
      selection = sel,
      engine = engine,
    )
  }.combine(updates.state) { s, u ->
    s.copy(update = (u as? com.c0d3h01.androidtweaker.core.update.UpdateState.Available)?.info)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

  override fun apply(profile: Profile) {
    controller.apply(profile)
  }

  override fun run(command: EngineCommand) {
    controller.run(command)
  }
}

interface HomeActions {
  fun apply(profile: Profile)
  fun run(command: EngineCommand)
}
