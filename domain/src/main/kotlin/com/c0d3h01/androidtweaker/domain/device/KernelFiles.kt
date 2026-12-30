package com.c0d3h01.androidtweaker.domain.device

import com.c0d3h01.androidtweaker.domain.measure.Native

/**
 * Reads the first line of many small kernel files at once.
 */
object KernelFiles {
  /**
   * One shell command that prints them. [patterns] are paths that may contain shell wildcards.
   * It uses only what is built into the shell: a `cat` per file would start a process each time.
   */
  fun script(patterns: List<String>): String =
    "for f in ${patterns.joinToString(" ")}; do v=; { read -r v < \"\$f\"; } 2>/dev/null; [ -n \"\$v\" ] && echo \"\$f=\$v\"; done; true"

  /**
   * The same for files the app may read itself, without a shell. The last part of a folder
   * may hold `*` and `[0-9]`. Rust reads them, in `measure/src/nodes.rs`.
   */
  fun read(folders: List<String>, files: List<String>): Map<String, String> =
    parse(String(Native.readNodes(folders.joinToString("\n").toByteArray(), files.joinToString("\n").toByteArray())))

  /** Path to value, in the order the files were listed. */
  fun parse(output: String): Map<String, String> = output.lineSequence().mapNotNull { line ->
    val at = line.indexOf('=')
    if (at <= 0 || line[0] != '/') null else line.substring(0, at) to line.substring(at + 1).trim()
  }.filter { it.second.isNotEmpty() }.toMap()
}

const val CPU_ROOT = "/sys/devices/system/cpu"
const val CPU_TICKS = "/proc/stat"
const val THERMAL_ROOT = "/sys/class/thermal"

val CORE_FILES = listOf(
  "online", "cpufreq/scaling_cur_freq", "cpufreq/cpuinfo_cur_freq", "cpufreq/cpuinfo_min_freq", "cpufreq/scaling_min_freq",
  "cpufreq/cpuinfo_max_freq", "cpufreq/scaling_max_freq", "cpufreq/scaling_governor",
)
const val GOVERNORS_FILE = "cpufreq/scaling_available_governors"

/** What the clusters offer, from one line each. `userspace` stays at one speed without a program that sets it. */
fun governorsFrom(lines: Collection<String>): List<String> =
  lines.flatMap { it.split(' ') }.filter { it.isNotBlank() && it != "userspace" }.distinct()

val THERMAL_FILES = listOf("type", "temp")
val GPU_FILES = listOf(
  "gpu_model", "model", "devfreq/cur_freq", "cur_freq", "devfreq/scaling_cur_freq", "scaling_cur_freq", "gpu_clock", "clk",
  "devfreq/min_freq", "min_freq", "scaling_min_freq", "devfreq/max_freq", "max_freq", "scaling_max_freq",
  "devfreq/governor", "governor", "gpu_governor", "gpu_busy_percentage", "utilization", "load", "gpubusy", "temp",
)

/** Splits `<root>/<entry>/<file>` values by entry; [root] has no trailing slash. */
private fun Map<String, String>.entriesUnder(root: String): Map<String, Map<String, String>> {
  val result = linkedMapOf<String, MutableMap<String, String>>()
  for ((path, value) in this) {
    if (!path.startsWith("$root/")) continue
    val rest = path.substring(root.length + 1)
    val at = rest.indexOf('/')
    if (at > 0) result.getOrPut(rest.substring(0, at), ::linkedMapOf)[rest.substring(at + 1)] = value
  }
  return result
}

fun coresFrom(values: Map<String, String>): List<CoreSample> =
  values.entriesUnder(CPU_ROOT).mapNotNull { (name, files) ->
    val index = name.removePrefix("cpu").toIntOrNull() ?: return@mapNotNull null
    fun kHz(vararg names: String) = normalizeKHz(names.firstNotNullOfOrNull { files["cpufreq/$it"]?.toLongOrNull() })
    CoreSample(
      index = index,
      online = index == 0 || files["online"] != "0",
      curKHz = kHz("scaling_cur_freq", "cpuinfo_cur_freq"),
      minKHz = kHz("cpuinfo_min_freq", "scaling_min_freq"),
      maxKHz = kHz("cpuinfo_max_freq", "scaling_max_freq"),
      governor = files["cpufreq/scaling_governor"],
    )
  }.sortedBy { it.index }

fun thermalFrom(values: Map<String, String>, normalize: (Long) -> Float?): List<ThermalZone> =
  rankThermalZones(
    values.entriesUnder(THERMAL_ROOT).values.mapNotNull { files ->
      val type = files["type"] ?: return@mapNotNull null
      val temp = files["temp"]?.toLongOrNull()?.let(normalize) ?: return@mapNotNull null
      type to temp
    },
  )

/** The GPU whose files are in [dir]; [files] are relative to it. */
fun gpuFrom(dir: String, files: Map<String, String>, normalizeTemp: (Long) -> Float?): GpuInfo {
  fun first(vararg names: String): Long? = names.firstNotNullOfOrNull { files[it]?.toLongOrNull() }
  return GpuInfo(
    path = dir,
    model = files["gpu_model"] ?: files["model"] ?: when {
      dir.contains("kgsl", true) -> "Adreno"
      dir.contains("mali", true) -> "Mali"
      else -> null
    },
    curHz = normalizeHz(first("devfreq/cur_freq", "devfreq/scaling_cur_freq", "cur_freq", "scaling_cur_freq", "gpu_clock", "clk")),
    minHz = normalizeHz(first("devfreq/min_freq", "min_freq", "scaling_min_freq")),
    maxHz = normalizeHz(first("devfreq/max_freq", "max_freq", "scaling_max_freq")),
    governor = files["devfreq/governor"] ?: files["gpu_governor"] ?: files["governor"],
    busyPercent = listOf("gpu_busy_percentage", "utilization", "load").firstNotNullOfOrNull { files[it]?.let(::parseSensorPercent) }
      ?: files["gpubusy"]?.let(::gpuBusyPercent),
    tempC = files["temp"]?.toLongOrNull()?.let(normalizeTemp),
  )
}
