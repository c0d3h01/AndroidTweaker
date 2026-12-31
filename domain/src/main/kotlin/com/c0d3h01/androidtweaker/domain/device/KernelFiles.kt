package com.c0d3h01.androidtweaker.domain.device

import com.c0d3h01.androidtweaker.domain.measure.Native
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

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
  fun parse(output: String): Map<String, String> = output.asked("nodeValues")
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
fun governorsFrom(lines: Collection<String>): List<String> = lines.toList().asked("governors")

val THERMAL_FILES = listOf("type", "temp")
val GPU_FILES = listOf(
  "gpu_model", "model", "devfreq/cur_freq", "cur_freq", "devfreq/scaling_cur_freq", "scaling_cur_freq", "gpu_clock", "clk",
  "devfreq/min_freq", "min_freq", "scaling_min_freq", "devfreq/max_freq", "max_freq", "scaling_max_freq",
  "devfreq/governor", "governor", "gpu_governor", "gpu_busy_percentage", "utilization", "load", "gpubusy", "temp",
)

fun coresFrom(values: Map<String, String>): List<CoreSample> = values.asked("cores")

/** The most useful zones first, and only the hottest of each name. */
fun thermalFrom(values: Map<String, String>): List<ThermalZone> = values.asked("zones")

@Serializable
private data class GpuFiles(val dir: String, val files: Map<String, String>)

/** The GPU whose files are in [dir]; [files] are relative to it. */
fun gpuFrom(dir: String, files: Map<String, String>): GpuInfo = GpuFiles(dir, files).asked("gpu")
