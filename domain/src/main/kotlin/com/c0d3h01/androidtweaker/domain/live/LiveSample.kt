package com.c0d3h01.androidtweaker.domain.live

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** One moment of the phone. A value that this phone or its access doesn't give is null. */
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
) {
  companion object {
    /** A line of the engine's `watch`, or null for anything else that it says. */
    fun parse(line: String): LiveSample? {
      val values = line.split(' ').mapNotNull { part ->
        part.split('=', limit = 2).takeIf { it.size == 2 }?.let { (name, value) -> name to value }
      }.toMap()
      if (values.keys.none { it in NAMES }) return null
      return LiveSample(
        fps = values["fps"]?.toFloatOrNull(),
        cpu = values["cpu"]?.toFloatOrNull(),
        cpuKHz = values["clock"]?.toLongOrNull(),
        cpuTemp = values["heat"]?.toFloatOrNull(),
        gpu = values["gpu"]?.toFloatOrNull(),
        gpuHz = values["gpuclock"]?.toLongOrNull(),
        gpuTemp = values["gpuheat"]?.toFloatOrNull(),
        ramTotalKb = values["ram"]?.toLongOrNull(),
        ramFreeKb = values["free"]?.toLongOrNull(),
        cpuTopKHz = values["top"]?.toLongOrNull(),
      )
    }

    private val NAMES = setOf("fps", "cpu", "clock", "heat", "gpu", "gpuclock", "gpuheat", "ram", "free")
  }
}

enum class LiveLevel { CALM, WARM, HOT }

/** A number, its unit, and how full (0 to 1) it is where that makes sense. */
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
  fun of(sample: LiveSample, screenHz: Float = 60f): LiveValue? = when (this) {
    FPS -> sample.fps?.let { LiveValue("${it.roundToInt()}", "", share(it / screenHz.coerceAtLeast(30f))) }
    CPU -> sample.cpu?.let(::percent)
    CPU_CLOCK -> sample.cpuKHz?.let { LiveValue(decimal(it / 1e6f, 2), "GHz", sample.cpuTopKHz?.takeIf { top -> top > 0 }?.let { top -> share(it.toFloat() / top) }) }
    CPU_TEMP -> sample.cpuTemp?.let { degrees(it, warm = 70f, hot = 85f) }
    GPU -> sample.gpu?.let(::percent)
    GPU_CLOCK -> sample.gpuHz?.let { LiveValue("${(it / 1e6f).roundToInt()}", "MHz") }
    GPU_TEMP -> sample.gpuTemp?.let { degrees(it, warm = 70f, hot = 85f) }
    RAM -> {
      val total = sample.ramTotalKb?.takeIf { it > 0 }
      val free = sample.ramFreeKb
      if (total == null || free == null) null else (100f * (total - free) / total).let { LiveValue("${it.roundToInt()}", "%", share(it / 100), level(it, 85f, 94f)) }
    }
    POWER -> sample.powerW?.let { LiveValue(decimal(abs(it), 1), "W", share(abs(it) / 10f)) }
    BATTERY -> sample.battery?.let { LiveValue("$it", "%", share(it / 100f), if (it <= 10) LiveLevel.HOT else if (it <= 20) LiveLevel.WARM else LiveLevel.CALM) }
    BATTERY_TEMP -> sample.batteryTemp?.let { degrees(it, warm = 40f, hot = 45f) }
    NETWORK -> sample.network?.let(::speed)
  }

  private fun percent(value: Float) = LiveValue("${value.roundToInt()}", "%", share(value / 100), level(value, 80f, 95f))

  /** The meter starts at 20 degrees: no phone in use is colder. */
  private fun degrees(value: Float, warm: Float, hot: Float) =
    LiveValue("${value.roundToInt()}", "°", share((value - 20) / (hot + 10 - 20)), level(value, warm, hot))

  private fun speed(bytes: Long): LiveValue = when {
    bytes >= 1_000_000 -> LiveValue(decimal(bytes / 1e6f, 1), "MB/s")
    else -> LiveValue("${bytes / 1000}", "KB/s")
  }

  private fun share(value: Float) = value.coerceIn(0f, 1f)

  private fun level(value: Float, warm: Float, hot: Float) = if (value >= hot) LiveLevel.HOT else if (value >= warm) LiveLevel.WARM else LiveLevel.CALM

  private fun decimal(value: Float, digits: Int) = String.format(Locale.US, "%.${digits}f", value)
}

/** One reading as it is shown. */
data class LiveCell(val reading: Reading, val value: LiveValue)
