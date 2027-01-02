package com.c0d3h01.androidtweaker.domain.live

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

// Reading the lines and judging the values is done in Rust, in `measure/src/live.rs`.

/** One moment of the phone. A value that this phone or its access doesn't give is null. */
@Serializable
data class LiveSample(
  val fps: Float? = null,
  val cpu: Float? = null,
  val cpuKHz: Long? = null,
  val cpuTemp: Float? = null,
  val gpu: Float? = null,
  val gpuHz: Long? = null,
  val gpuTemp: Float? = null,
  val ramTotalKb: Long? = null,
  val ramFreeKb: Long? = null,
  val powerW: Float? = null,
  val batteryTemp: Float? = null,
  val battery: Int? = null,
  /** Bytes per second in both directions. */
  val network: Long? = null,
  /** The highest speed that the CPU has. */
  val cpuTopKHz: Long? = null,
  /** The highest speed that the GPU has. */
  val gpuTopHz: Long? = null,
) {
  @Transient private var known: Pair<Float, Map<Reading, LiveValue>>? = null

  /** What there is to show. It is asked for again and again while it is drawn. */
  internal fun values(screenHz: Float): Map<Reading, LiveValue> =
    known?.takeIf { it.first == screenHz }?.second ?: Values(this, screenHz).asked<_, Map<Reading, LiveValue>>("liveValues").also { known = screenHz to it }

  companion object {
    /** A line of the engine's `watch`, or null for anything else that it says. */
    fun parse(line: String): LiveSample? = line.asked("liveSample")
  }
}

@Serializable
private data class Values(val sample: LiveSample, val screenHz: Float)

enum class LiveLevel { CALM, WARM, HOT }

/** A number, its unit, and how full (0 to 1) it is where that makes sense. */
@Serializable
data class LiveValue(val number: String, val unit: String = "", val share: Float? = null, val level: LiveLevel = LiveLevel.CALM)

/** What the overlay and the widgets can show, in the order they show it. */
enum class Reading(
  val key: String,
  /** The widest number it usually has. Room for it is kept, so that the overlay doesn't change its size all the time. */
  val widest: String,
  /** Android hides it from apps; the ADB shell or root can read it. */
  val needsShell: Boolean = false,
) {
  FPS("fps", "100", needsShell = true),
  CPU("cpu", "100", needsShell = true),
  CPU_CLOCK("cpu_clock", "0.00"),
  CPU_TEMP("cpu_temp", "00", needsShell = true),
  GPU("gpu", "100", needsShell = true),
  GPU_CLOCK("gpu_clock", "000", needsShell = true),
  GPU_TEMP("gpu_temp", "00", needsShell = true),
  RAM("ram", "00"),
  POWER("power", "0.0"),
  BATTERY("battery", "00"),
  BATTERY_TEMP("battery_temp", "00"),
  NETWORK("network", "000"),
  ;

  /** Null while there is nothing to show. [screenHz] is what full speed means for FPS. */
  fun of(sample: LiveSample, screenHz: Float = 60f): LiveValue? = sample.values(screenHz)[this]
}

/** One reading as it is shown. */
data class LiveCell(val reading: Reading, val value: LiveValue)
