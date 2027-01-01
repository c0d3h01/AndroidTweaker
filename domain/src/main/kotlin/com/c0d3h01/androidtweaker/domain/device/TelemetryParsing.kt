package com.c0d3h01.androidtweaker.domain.device

import com.c0d3h01.androidtweaker.domain.measure.asked
import java.util.Locale
import kotlinx.serialization.Serializable

// The parsing is done in Rust, in `measure/src/device.rs`.

/** Neighbours with the same lowest and highest speed belong together. */
fun clusterCores(cores: List<CoreSample>): List<CpuCluster> = cores.asked("clusters")

/** What `/proc/meminfo` says, in bytes. */
@Serializable
data class KernelMemory(val totalBytes: Long, val availableBytes: Long, val swapTotalBytes: Long?, val swapFreeBytes: Long?)

fun parseMeminfo(text: String): KernelMemory? = text.asked("memory")

/** The name of the GPU in what Android's graphics driver says about itself. */
fun gpuRendererName(gles: String): String? = gles.asked("gpuName")

/** CPU time since the start of the phone. */
@Serializable
data class CpuTicks(val busy: Long, val idle: Long) {
  fun usageSince(previous: CpuTicks): Float? = Usage(this, previous).asked("usage")
}

@Serializable
private data class Usage(val now: CpuTicks, val before: CpuTicks)

/** The `cpu` line of `/proc/stat`. */
fun parseCpuTicks(line: String): CpuTicks? = line.asked("ticks")

fun formatHz(hz: Long?): String =
  when {
    hz == null -> "—"
    hz >= 1_000_000_000 -> String.format(Locale.US, "%.2f\u00A0GHz", hz / 1_000_000_000.0)
    hz >= 1_000_000 -> String.format(Locale.US, "%.0f\u00A0MHz", hz / 1_000_000.0)
    hz >= 1_000 -> String.format(Locale.US, "%.0f\u00A0kHz", hz / 1_000.0)
    else -> "$hz\u00A0Hz"
  }

fun formatKHz(khz: Long?): String =
  when {
    khz == null -> "—"
    khz >= 1_000_000 -> String.format(Locale.US, "%.2f\u00A0GHz", khz / 1_000_000.0)
    else -> String.format(Locale.US, "%.0f\u00A0MHz", khz / 1_000.0)
  }

fun formatBytes(bytes: Long?): String =
  when {
    bytes == null -> "—"
    // Storage has no use for tenths.
    bytes >= 100L shl 30 -> String.format(Locale.US, "%.0f\u00A0GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 30 -> String.format(Locale.US, "%.1f\u00A0GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.US, "%.0f\u00A0MB", bytes / (1L shl 20).toDouble())
    else -> String.format(Locale.US, "%.0f\u00A0KB", bytes / 1024.0)
  }
