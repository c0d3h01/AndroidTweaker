package com.c0d3h01.androidtweaker.feature.device

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.platform.HardwareReader
import com.c0d3h01.androidtweaker.core.platform.SystemStatusReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.device.CpuTicks
import com.c0d3h01.androidtweaker.domain.device.SystemStatus
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.domain.device.ThermalZone
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.abs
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
  /** Rolling history of the average core load. */
  val cpuLoad: List<Float> = emptyList(),
  val loading: Boolean = true,
  val lastReadFailed: Boolean = false,
  val comparisonSamples: List<ComparisonSample> = emptyList(),
)

data class ComparisonSample(val at: Long, val clockKHz: Long?, val temperatureC: Float?, val drawW: Float?)

private data class Sample(
  val snapshot: TelemetrySnapshot?,
  val system: SystemStatus?,
  val usage: Float?,
  val battery: BatteryReading?,
)

/** Samples only while a screen collects, every two seconds. */
@HiltViewModel
class DeviceViewModel @Inject constructor(
  private val hardware: HardwareReader,
  private val battery: BatteryReader,
  private val status: SystemStatusReader,
  access: ShellAccess,
  @IoDispatcher io: CoroutineDispatcher,
) : ViewModel() {
  private val samples = flow {
    var previous: CpuTicks? = null
    while (true) {
      val started = SystemClock.elapsedRealtime()
      val snapshot = try {
        hardware.read()
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        null
      }
      val ticks = snapshot?.ticks
      val usage = previous?.let { ticks?.usageSince(it) }
      previous = ticks
      emit(Sample(snapshot, runCatching { status.read() }.getOrNull(), usage, runCatching { battery.read() }.getOrNull()))
      delay((2_000L - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(250L))
    }
  }.flowOn(io)

  val state: StateFlow<DeviceUiState> = samples
    .runningFold(DeviceUiState()) { acc, s ->
      val snap = s.snapshot ?: return@runningFold acc.copy(system = s.system, loading = false, lastReadFailed = true, cpuLoad = emptyList())
      acc.copy(
        // Android gives every app the heat of the battery, also where it hides all other sensors.
        snapshot = s.battery?.tempC?.takeIf { snap.thermal.none { zone -> zone.name.startsWith(BATTERY_ZONE) } }?.let { snap.copy(thermal = snap.thermal + ThermalZone(BATTERY_ZONE, it)) } ?: snap,
        lastReadFailed = false,
        comparisonSamples = (acc.comparisonSamples + ComparisonSample(
          snap.capturedAt, snap.cpu.peakKHz, s.battery?.tempC,
          s.battery?.takeUnless { it.isPlugged }?.powerW?.let { abs(it) },
        )).takeLast(10),
        system = s.system,
        loading = false,
        cpuLoad = s.usage?.let { (acc.cpuLoad + it).takeLast(HISTORY) } ?: acc.cpuLoad,
      )
    }
    .combine(access.mode) { s, mode -> s.copy(mode = mode) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeviceUiState())

  internal companion object {
    const val BATTERY_ZONE = "Battery"
    const val HISTORY = 60
  }
}
