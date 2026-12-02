package com.c0d3h01.androidtweaker.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.platform.SystemStatusReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.device.SystemStatus
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

data class DeviceUiState(
  val snapshot: TelemetrySnapshot? = null,
  val system: SystemStatus? = null,
  val mode: AccessMode = AccessMode.NONE,
  /** Rolling history of peak CPU kHz, average core load and hottest zone. */
  val cpuPeak: List<Float> = emptyList(),
  val cpuLoad: List<Float> = emptyList(),
  val hottest: List<Float> = emptyList(),
  val clusterHistory: Map<String, List<Float>> = emptyMap(),
  val loading: Boolean = true,
)

private data class Sample(val snapshot: TelemetrySnapshot?, val system: SystemStatus?)

/** Samples only while a screen collects, every two seconds. */
@HiltViewModel
class DeviceViewModel @Inject constructor(
  private val hardware: HardwareReader,
  private val status: SystemStatusReader,
  access: ShellAccess,
  @IoDispatcher io: CoroutineDispatcher,
) : ViewModel() {
  private val samples = flow {
    while (true) {
      val snapshot = try {
        hardware.read()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        null
      }
      emit(Sample(snapshot, runCatching { status.read() }.getOrNull()))
      delay(2_000)
    }
  }.flowOn(io)

  val state: StateFlow<DeviceUiState> = samples
    .runningFold(DeviceUiState()) { acc, s ->
      val snap = s.snapshot ?: return@runningFold acc.copy(system = s.system, loading = false)
      acc.copy(
        snapshot = snap,
        system = s.system,
        loading = false,
        cpuPeak = snap.cpu.peakKHz?.let { (acc.cpuPeak + it.toFloat()).takeLast(HISTORY) } ?: acc.cpuPeak,
        cpuLoad = snap.cpu.averageLoad?.let { (acc.cpuLoad + it * 100f).takeLast(HISTORY) } ?: acc.cpuLoad,
        hottest = snap.thermal.maxOfOrNull { it.tempC }?.let { (acc.hottest + it).takeLast(HISTORY) } ?: acc.hottest,
        clusterHistory = snap.cpu.clusters.associate { c ->
          val prev = acc.clusterHistory[c.key].orEmpty()
          c.key to (c.curKHz?.let { (prev + it.toFloat()).takeLast(HISTORY) } ?: prev)
        },
      )
    }
    .combine(access.mode) { s, mode -> s.copy(mode = mode) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeviceUiState())

  private companion object {
    const val HISTORY = 60
  }
}
