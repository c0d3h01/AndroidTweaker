package com.c0d3h01.androidtweaker.screenshots

import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.platform.InstalledApp
import com.c0d3h01.androidtweaker.core.platform.Keep
import com.c0d3h01.androidtweaker.domain.access.AccessMode
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateHealth
import com.c0d3h01.androidtweaker.domain.battery.analysis.screenStatsOf
import com.c0d3h01.androidtweaker.domain.device.CoreSample
import com.c0d3h01.androidtweaker.domain.device.CpuInfo
import com.c0d3h01.androidtweaker.domain.device.DeviceInfo
import com.c0d3h01.androidtweaker.domain.device.GpuInfo
import com.c0d3h01.androidtweaker.domain.device.MemoryStats
import com.c0d3h01.androidtweaker.domain.device.NetworkInfo
import com.c0d3h01.androidtweaker.domain.device.NetworkState
import com.c0d3h01.androidtweaker.domain.device.NetworkTransport
import com.c0d3h01.androidtweaker.domain.device.StorageStats
import com.c0d3h01.androidtweaker.domain.device.SystemStatus
import com.c0d3h01.androidtweaker.domain.device.TelemetrySnapshot
import com.c0d3h01.androidtweaker.domain.device.ThermalZone
import com.c0d3h01.androidtweaker.domain.tuning.ChargingSettings
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.domain.tuning.ProfileSelection
import com.c0d3h01.androidtweaker.domain.tuning.SleepGroup
import com.c0d3h01.androidtweaker.domain.tuning.SleepJudged
import com.c0d3h01.androidtweaker.domain.tuning.Sleeper
import com.c0d3h01.androidtweaker.domain.tuning.Sleeping
import com.c0d3h01.androidtweaker.domain.tuning.TuningSettings
import com.c0d3h01.androidtweaker.feature.battery.BatteryUiState
import com.c0d3h01.androidtweaker.feature.device.DeviceUiState
import com.c0d3h01.androidtweaker.feature.home.HomeUiState
import com.c0d3h01.androidtweaker.feature.tune.TuneUiState
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepRow
import com.c0d3h01.androidtweaker.feature.tune.sleep.SleepUiState
import kotlin.math.sin

/** Deterministic, realistic data for screenshot rendering. */
object Fixtures {
  private const val NOW = 1_764_662_400_000L
  private const val MIN = 60_000L

  val reading = BatteryReading(
    at = NOW, level = 76, status = BatteryStatus.DISCHARGING, plugged = Plugged.NONE, currentMa = -412, voltageMv = 3_968,
    tempC = 31.4f, chargeCounterUah = 3_500_000, designMah = 5_000, fullMah = 4_610, cycles = 212, health = "Good", screenOn = true,
  )

  val samples: List<BatterySample> = (0 until 288).map { i ->
    val t = NOW - (287 - i) * 5 * MIN
    val charging = i in 90..130
    val level = when {
      i < 90 -> 64 - i * 40 / 90
      i <= 130 -> 24 + (i - 90) * 72 / 40
      else -> 96 - (i - 130) * 20 / 157
    }
    BatterySample(t, level, 29f + 4f * sin(i / 18.0).toFloat() + if (charging) 5f else 0f, if (charging) 2_400 else -380, 3_950, charging, i % 7 != 0)
  }

  val sessions = listOf(
    BatterySession(NOW - 30 * 60 * MIN, NOW - 29 * 60 * MIN, true, 18, 82, 3_000, 22f, 36.5f, Plugged.AC, 86, 4_680, 0, 3_600_000, 0),
    BatterySession(NOW - 29 * 60 * MIN, NOW - 16 * 60 * MIN, false, 82, 24, 0, 4f, 34f, Plugged.NONE, 0, null, 15_000_000, 31_000_000, 22_000_000),
    BatterySession(NOW - 16 * 60 * MIN, NOW - 15 * 60 * MIN, true, 24, 100, 3_520, 27f, 41.2f, Plugged.AC, 58, 4_630, 0, 3_400_000, 0),
    BatterySession(NOW - 15 * 60 * MIN, NOW - 60 * MIN, false, 100, 77, 0, 3f, 33f, Plugged.NONE, 0, null, 12_000_000, 38_000_000, 29_000_000),
  )

  val battery = BatteryUiState(
    reading = reading,
    settings = BatterySettings(monitorEnabled = true),
    monitor = MonitorStatus.RUNNING,
    samples = samples,
    sessions = sessions,
    health = estimateHealth(sessions, 5_000, 4_610, 212),
    screen = screenStatsOf(sessions),
    remainingMs = 11 * 60 * MIN + 20 * MIN,
    drainOn = 7.8f,
    drainOff = 0.9f,
  )

  private fun core(i: Int, cur: Long, max: Long, min: Long = 300_000) = CoreSample(i, true, cur, min, max, "walt")

  val snapshot = TelemetrySnapshot(
    capturedAt = NOW,
    device = DeviceInfo("Google", "Pixel 9 Pro", "Tensor G4", "16", 36, "arm64-v8a", "6.1.99-android15", "2026-11-05"),
    cpu = CpuInfo(
      listOf(
        core(0, 1_200_000, 1_950_000), core(1, 820_000, 1_950_000), core(2, 1_500_000, 1_950_000), core(3, 600_000, 1_950_000),
        core(4, 2_100_000, 2_600_000, 400_000), core(5, 1_700_000, 2_600_000, 400_000), core(6, 2_400_000, 2_600_000, 400_000),
        core(7, 2_900_000, 3_100_000, 700_000),
      ),
    ),
    gpu = GpuInfo("/sys/class/misc/mali0/device", "Mali-G715", 650_000_000, 150_000_000, 940_000_000, "dvfs", 38, 44f),
    thermal = listOf(ThermalZone("CPU", 47.5f), ThermalZone("SoC", 44.2f), ThermalZone("GPU", 43.8f), ThermalZone("Skin", 36.1f), ThermalZone("Battery", 31.4f), ThermalZone("Charger", 29.9f)),
    memory = MemoryStats(16L shl 30, 6L shl 30, 8L shl 30, 6L shl 30, 8L shl 30),
    storage = StorageStats(256L shl 30, 97L shl 30),
  )

  private val cpuLoad = (0 until 40).map { 35f + 25f * sin(it / 4.0).toFloat() + (it % 5) * 3f }

  val device = DeviceUiState(
    snapshot = snapshot,
    system = SystemStatus(false, 1, 120f, "1344×2992", NetworkInfo(NetworkState.VALIDATED, NetworkTransport.WI_FI, false)),
    mode = AccessMode.ROOT,
    cpuLoad = cpuLoad,
    loading = false,
  )

  val selection = ProfileSelection(code = Profile.PERFORMANCE.code, access = AccessMode.ROOT.name, reapplyOnBoot = true)

  private val smart = com.c0d3h01.androidtweaker.core.automation.SmartStatus(
    active = true, profile = com.c0d3h01.androidtweaker.domain.tuning.Profile.PERFORMANCE,
    reason = com.c0d3h01.androidtweaker.domain.tuning.AutoReason.APP,
  )

  val home = HomeUiState(
    smart = smart,
    reading = reading,
    estimateMs = 11 * 60 * MIN + 20 * MIN,
    snapshot = snapshot,
    mode = AccessMode.ROOT,
    selection = selection,
    engine = EngineActivity(),
    chargeLimit = 80,
    samples = samples,
    health = 92,
    cpuUse = 34f,
    network = 245_000,
    widgets = 2,
    battery = BatterySettings(monitorEnabled = true, notifyLevel = true, notifyHighTemp = true),
  )

  val tune = TuneUiState(
    mode = AccessMode.ROOT,
    governors = listOf("walt", "schedutil"),
    reading = reading,
    thermal = snapshot.thermal,
    selection = selection,
    features = TuningSettings(
      charging = ChargingSettings(chargeLimit = 80, tempFuse = 45),
      forceDoze = true, autoPowerSave = true, phantomLimit = 32, peakFps = 120,
      heavyApps = setOf("com.game.one", "com.game.two"), bloat = setOf("com.oem.weather", "com.oem.store", "com.facebook.appmanager"),
    ),
    engine = EngineActivity(),
    charging = com.c0d3h01.androidtweaker.core.automation.ChargingStatus.HOLDING,
    auto = com.c0d3h01.androidtweaker.domain.tuning.AutoProfileSettings(
      enabled = true, detect = true, apps = mapOf(
        "com.game.one" to com.c0d3h01.androidtweaker.domain.tuning.AppRule(com.c0d3h01.androidtweaker.domain.tuning.Profile.PERFORMANCE.code, 120, 90),
        "com.game.two" to com.c0d3h01.androidtweaker.domain.tuning.AppRule(com.c0d3h01.androidtweaker.domain.tuning.Profile.PERFORMANCE.code),
        "com.reader" to com.c0d3h01.androidtweaker.domain.tuning.AppRule(refreshHz = 60),
      ),
      night = true, lastsUntil = 22 * 60, chargingProfile = com.c0d3h01.androidtweaker.domain.tuning.Profile.BALANCED.code,
    ),
    smart = smart,
    sleep = Sleeping(enabled = true, asleep = mapOf("com.browser" to Sleeper(NOW, auto = true, percent = 6.2f), "com.maps" to Sleeper(NOW))),
    detected = mapOf(
      "com.camera" to com.c0d3h01.androidtweaker.domain.tuning.FoundApp(com.c0d3h01.androidtweaker.domain.tuning.AppKind.EVERYDAY, hard = true, declared = true, com.c0d3h01.androidtweaker.domain.tuning.AppWork()),
    ),
  )

  val update = com.c0d3h01.androidtweaker.domain.update.UpdateInfo(
    version = com.c0d3h01.androidtweaker.domain.update.Version(3, 1, 0),
    tag = "v3.1.0", title = "AndroidTweaker 3.1.0", notes = "- In-app updates\n- Layout fixes",
    pageUrl = "https://github.com/c0d3h01/AndroidTweaker/releases/tag/v3.1.0", publishedAt = "2026-12-02T12:00:00Z",
    apk = com.c0d3h01.androidtweaker.domain.update.GitHubAsset("androidtweaker-3.1.0.apk", "https://example.invalid/a.apk", 4_100_000),
    sha256 = null, checksumAsset = null,
  )

  private fun sleepRow(name: String, label: String, judged: SleepJudged, sleeper: Sleeper? = null, keep: Keep? = null, chosen: Boolean = false, woken: Boolean = false) =
    SleepRow(InstalledApp(name, label, system = false), judged, sleeper, keep, chosen, woken)

  val sleeping = SleepUiState(
    AccessMode.ROOT, measured = true,
    rows = listOf(
      sleepRow("com.browser", "Browser", SleepJudged(SleepGroup.ASLEEP), tune.sleep.asleep["com.browser"]),
      sleepRow("com.camera", "Camera", SleepJudged(SleepGroup.OTHER, percent = 0.2f)),
      sleepRow("com.chat", "Chat", SleepJudged(SleepGroup.AWAKE), chosen = true),
      sleepRow("com.keys", "Keyboard", SleepJudged(SleepGroup.AWAKE), keep = Keep.KEYBOARD),
      sleepRow("com.maps", "Maps", SleepJudged(SleepGroup.ASLEEP), tune.sleep.asleep["com.maps"]),
      sleepRow("com.news", "News", SleepJudged(SleepGroup.AWAKE, percent = 4f), woken = true),
      sleepRow("com.themes", "Theme Store", SleepJudged(SleepGroup.READY, unusedDays = 21)),
    ),
  )

  val apps = listOf(
    com.c0d3h01.androidtweaker.core.platform.InstalledApp("com.camera", "Camera", system = false),
    com.c0d3h01.androidtweaker.core.platform.InstalledApp("com.game.one", "Game One", system = false),
    com.c0d3h01.androidtweaker.core.platform.InstalledApp("com.game.two", "Game Two", system = false),
    com.c0d3h01.androidtweaker.core.platform.InstalledApp("com.reader", "Reader", system = false),
  )
}
