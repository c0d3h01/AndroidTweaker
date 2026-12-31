package com.c0d3h01.androidtweaker.domain.device

import kotlinx.serialization.Serializable

/** Pure models for the live instrument screens. */
data class DeviceInfo(
  val manufacturer: String?,
  val model: String,
  val soc: String?,
  val android: String,
  val sdk: Int,
  val abi: String?,
  val kernel: String?,
  val securityPatch: String? = null,
)

@Serializable
data class CoreSample(
  val index: Int,
  val online: Boolean,
  val curKHz: Long?,
  val minKHz: Long?,
  val maxKHz: Long?,
  val governor: String?,
) {
  /** 0..1 position of the current clock within the core's envelope. */
  val load: Float?
    get() {
      val cur = curKHz ?: return null
      val max = maxKHz?.takeIf { it > 0 } ?: return null
      return (cur.toFloat() / max).coerceIn(0f, 1f)
    }
}

@Serializable
data class CpuCluster(
  val label: String,
  val cores: List<CoreSample>,
  val governor: String?,
  val curKHz: Long?,
  val minKHz: Long?,
  val maxKHz: Long?,
) {
  /** Stable identity across samples. */
  val key: String get() = "$label-${cores.firstOrNull()?.index ?: 0}"
}

data class CpuInfo(val cores: List<CoreSample>) {
  val clusters: List<CpuCluster> = clusterCores(cores)
  val peakKHz: Long? get() = cores.asSequence().filter { it.online }.mapNotNull { it.curKHz }.maxOrNull()
  val onlineCount: Int get() = cores.count { it.online }

  /** Mean per-core clock position, a cheap proxy for load without /proc/stat access. */
  val averageLoad: Float? get() = cores.filter { it.online }.mapNotNull { it.load }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
}

@Serializable
data class GpuInfo(
  val path: String?,
  val model: String?,
  val curHz: Long?,
  val minHz: Long?,
  val maxHz: Long?,
  val governor: String?,
  val busyPercent: Int?,
  val tempC: Float?,
)

@Serializable
data class ThermalZone(val name: String, val tempC: Float)

/** The hottest zone of a [chip]. Many phones have several, such as "CPU 0" and "CPU 1". */
fun List<ThermalZone>.hottest(chip: String): Float? = filter { it.name.startsWith(chip) }.maxOfOrNull { it.tempC }

data class MemoryStats(
  val totalBytes: Long,
  val availableBytes: Long,
  val swapTotalBytes: Long?,
  val swapFreeBytes: Long?,
  val zramBytes: Long?,
) {
  val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0)
  val usedFraction: Float get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

data class StorageStats(val totalBytes: Long, val availableBytes: Long) {
  val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0)
  val usedFraction: Float get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

data class TelemetrySnapshot(
  val capturedAt: Long,
  val device: DeviceInfo,
  val cpu: CpuInfo,
  val gpu: GpuInfo?,
  val thermal: List<ThermalZone>,
  val memory: MemoryStats?,
  val storage: StorageStats?,
  /** CPU time counters; two snapshots give the usage in between. */
  val ticks: CpuTicks? = null,
)

enum class NetworkState { DISCONNECTED, CAPTIVE_PORTAL, VALIDATED, UNVALIDATED, LOCAL_ONLY }

enum class NetworkTransport { VPN, WI_FI, CELLULAR, ETHERNET, BLUETOOTH, OTHER }

data class NetworkInfo(val state: NetworkState, val transport: NetworkTransport? = null, val metered: Boolean? = null)

/** Framework-only state that never needs a shell. */
data class SystemStatus(
  val powerSaver: Boolean?,
  val thermalStatus: Int?,
  val refreshRateHz: Float?,
  val resolution: String?,
  val network: NetworkInfo?,
)
