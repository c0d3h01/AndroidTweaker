package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import kotlinx.serialization.Serializable

/** Software charge holds; disabled until the user opts in. */
@Serializable
data class ChargingSettings(
  val chargeLimit: Int = 0,
  val chargeBypass: Boolean = false,
  val tempFuse: Int = 0,
) {
  val active: Boolean get() = chargeLimit > 0 || chargeBypass || tempFuse > 0

  fun sanitized(): ChargingSettings = copy(
    chargeLimit = if (chargeLimit == 0) 0 else chargeLimit.coerceIn(50..100),
    tempFuse = if (tempFuse == 0) 0 else tempFuse.coerceIn(35..60),
  )

  companion object {
    val LIMIT_OPTIONS = listOf(0, 60, 70, 80, 90, 100)
    val FUSE_OPTIONS = listOf(0, 40, 45, 50, 55)
  }
}

/** Resolution presets the engine understands through `wm size`. */
enum class Resolution(val key: String) {
  DEFAULT("default"),
  LOW("low"),
  WIDE("16:9"),
  ;

  companion object {
    fun fromKey(key: String?): Resolution = entries.firstOrNull { it.key == key } ?: DEFAULT
  }
}

/** When Android ends background apps to free memory. */
enum class LowMemory(val key: String) {
  DEFAULT(""),
  KEEP("keep"),
  FREE("free"),
  ;

  companion object {
    fun fromKey(key: String?): LowMemory = entries.firstOrNull { it.key == key } ?: DEFAULT
  }
}

/**
 * Global feature switches that are not tied to a profile. Mirrored into
 * `custom/features.conf`; zero/empty means "leave the device alone".
 */
@Serializable
data class TuningSettings(
  val charging: ChargingSettings = ChargingSettings(),
  val throttleOff: Boolean = false,
  val forceDoze: Boolean = false,
  val dozeWhitelist: Set<String> = emptySet(),
  val autoDataSaver: Boolean = false,
  val autoPowerSave: Boolean = false,
  val killBackground: Boolean = false,
  val disableLogs: Boolean = false,
  val phantomLimit: Int = 0,
  val wifiSleep: Boolean = false,
  val scanAlways: Boolean = false,
  val heavyApps: Set<String> = emptySet(),
  val lightApps: Set<String> = emptySet(),
  val bloat: Set<String> = emptySet(),
  val resolution: String = Resolution.DEFAULT.key,
  val peakFps: Int = 0,
  val doubleTapWake: Boolean = false,
  /** Works while the Gaming profile runs, on MediaTek GPUs. */
  val gpuLock: Boolean = false,
  val lowMemory: String = LowMemory.DEFAULT.key,
) {
  val resolutionPreset: Resolution get() = Resolution.fromKey(resolution)

  /** Whether any screen transition automation is enabled. */
  val screenAutomation: Boolean get() = forceDoze || killBackground || autoPowerSave || autoDataSaver

  fun sanitized(): TuningSettings {
    val validLight = lightApps.mapNotNull(::cleanPackage).toSet()
    return copy(
      charging = charging.sanitized(),
      phantomLimit = if (phantomLimit == 0) 0 else phantomLimit.coerceIn(PHANTOM_RANGE),
      peakFps = if (peakFps == 0) 0 else peakFps.coerceIn(FPS_RANGE),
      // A package cannot be heavy and light at once; light wins the tie.
      heavyApps = heavyApps.mapNotNull(::cleanPackage).toSet() - validLight,
      lightApps = validLight,
      dozeWhitelist = dozeWhitelist.mapNotNull(::cleanPackage).toSet(),
      bloat = bloat.mapNotNull(::cleanPackage).toSet(),
      resolution = resolutionPreset.key,
      lowMemory = LowMemory.fromKey(lowMemory).key,
    )
  }

  /** `KEY=value` lines that the engine reads before any command. */
  fun conf(): String {
    val c = sanitized()
    fun flag(value: Boolean) = if (value) "1" else "0"
    fun list(values: Set<String>) = values.sorted().joinToString(" ")
    fun optional(value: Int) = if (value == 0) "" else value.toString()
    return buildString {
      appendLine("# AndroidTweaker — generated feature switches. Rewritten on every change.")
      appendLine("FEATURE_CHARGE_LIMIT=${optional(c.charging.chargeLimit)}")
      appendLine("FEATURE_CHARGE_BYPASS=${flag(c.charging.chargeBypass)}")
      appendLine("FEATURE_TEMP_FUSE=${optional(c.charging.tempFuse)}")
      appendLine("FEATURE_THROTTLE_OFF=${flag(c.throttleOff)}")
      appendLine("FEATURE_GPU_LOCK=${flag(c.gpuLock)}")
      appendLine("FEATURE_FORCE_DOZE=${flag(c.forceDoze)}")
      appendLine("FEATURE_DOZE_WHITELIST=\"${list(c.dozeWhitelist)}\"")
      appendLine("FEATURE_DISABLE_LOGS=${flag(c.disableLogs)}")
      appendLine("FEATURE_PHANTOM_LIMIT=${optional(c.phantomLimit)}")
      appendLine("FEATURE_LOW_MEMORY=${c.lowMemory}")
      appendLine("FEATURE_WIFI_SLEEP=${flag(c.wifiSleep)}")
      appendLine("FEATURE_SCAN_ALWAYS=${flag(c.scanAlways)}")
      appendLine("FEATURE_DOUBLE_TAP=${flag(c.doubleTapWake)}")
      appendLine("FEATURE_HEAVY=\"${list(c.heavyApps)}\"")
      appendLine("FEATURE_LIGHT=\"${list(c.lightApps)}\"")
      appendLine("FEATURE_BLOAT=\"${list(c.bloat)}\"")
      appendLine("RESOLUTION=${c.resolution}")
      appendLine("PEAK_FPS=${c.peakFps}")
    }
  }

  companion object {
    val PHANTOM_RANGE = 4..64
    val FPS_RANGE = 30..240
    val PHANTOM_OPTIONS = listOf(0, 8, 16, 32, 64)
    val FPS_OPTIONS = listOf(0, 60, 90, 120)
    private val PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

    fun cleanPackage(value: String): String? = value.trim().takeIf { PACKAGE.matches(it) }

    /** Reads the 2.x `feature_switches` preference layout. */
    @Suppress("UNCHECKED_CAST")
    fun fromLegacy(p: Map<String, Any?>): TuningSettings {
      fun bool(key: String) = p[key] as? Boolean ?: false
      fun int(key: String) = (p[key] as? Number)?.toInt() ?: 0
      fun set(key: String) = (p[key] as? Set<String>).orEmpty()
      return TuningSettings(
        charging = ChargingSettings(int("chargeLimit"), bool("chargeBypass"), int("tempFuse")),
        throttleOff = bool("throttleOff"),
        forceDoze = bool("forceDoze"),
        dozeWhitelist = set("dozeWhitelist"),
        autoDataSaver = bool("autoDataSaver"),
        autoPowerSave = bool("autoPowerSave"),
        killBackground = bool("killBackground"),
        disableLogs = bool("disableLogs"),
        phantomLimit = int("phantomLimit"),
        wifiSleep = bool("wifiSleep"),
        scanAlways = bool("scanAlways"),
        heavyApps = set("heavyApps"),
        lightApps = set("lightApps"),
        bloat = set("bloat"),
        resolution = p["resolution"] as? String ?: Resolution.DEFAULT.key,
        peakFps = int("peakFps"),
      ).sanitized()
    }
  }
}

/** Which backend a group of controls needs. Shared by the UI and the mutation boundary. */
enum class TuningFeature(val needsRoot: Boolean = false) {
  PROFILES(true), CHARGING(true), THERMAL(true), LOGGING(true), ROOT_MAINTENANCE(true),
  POWER, NETWORK, DISPLAY, PACKAGES, MAINTENANCE;

  fun available(mode: AccessMode): Boolean = if (needsRoot) mode.isRoot else mode.hasShell
}

object TuningAccess {
  /** Drops changes the current backend could not enforce, so a stale UI cannot persist them. */
  fun allowedChanges(current: TuningSettings, requested: TuningSettings, mode: AccessMode): TuningSettings {
    if (!mode.hasShell) return current
    val clean = requested.sanitized()
    return if (mode.isRoot) clean else clean.copy(
      charging = current.charging,
      throttleOff = current.throttleOff,
      gpuLock = current.gpuLock,
      disableLogs = current.disableLogs,
    )
  }
}
