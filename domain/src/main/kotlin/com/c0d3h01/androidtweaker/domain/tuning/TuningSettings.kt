package com.c0d3h01.androidtweaker.domain.tuning

import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** Software charge holds; disabled until the user opts in. */
@Serializable
data class ChargingSettings(
  val chargeLimit: Int = 0,
  val chargeBypass: Boolean = false,
  val tempFuse: Int = 0,
) {
  val active: Boolean get() = chargeLimit > 0 || chargeBypass || tempFuse > 0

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
  /** The heavy apps that run with a lower resolution, for lack of a performance mode. */
  val scaledApps: Set<String> = emptySet(),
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

  /** Keeps to what is allowed. The rules are in Rust, in `measure/src/settings.rs`. */
  fun sanitized(): TuningSettings = asked("cleanTuning")

  /** `KEY=value` lines that the engine reads before any command. */
  fun conf(): String = asked("tuningConf")

  companion object {
    val PHANTOM_OPTIONS = listOf(0, 8, 16, 32, 64)
    val FPS_OPTIONS = listOf(0, 60, 90, 120)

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

@Serializable
private data class Request(val current: TuningSettings, val requested: TuningSettings, val shell: Boolean, val root: Boolean)

object TuningAccess {
  /** Drops changes the current backend could not enforce, so a stale UI cannot persist them. */
  fun allowedChanges(current: TuningSettings, requested: TuningSettings, mode: AccessMode): TuningSettings =
    Request(current, requested, mode.hasShell, mode.isRoot).asked("allowedTuning")
}
