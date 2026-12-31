package com.c0d3h01.androidtweaker.feature.battery

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.c0d3h01.androidtweaker.core.common.IoDispatcher
import com.c0d3h01.androidtweaker.core.common.Sharing
import com.c0d3h01.androidtweaker.core.data.history.BatteryHistoryRepository
import com.c0d3h01.androidtweaker.core.data.store.BatterySettingsStore
import com.c0d3h01.androidtweaker.core.monitor.MonitorLauncher
import com.c0d3h01.androidtweaker.core.platform.AppCatalog
import com.c0d3h01.androidtweaker.core.monitor.MonitorStatus
import com.c0d3h01.androidtweaker.core.platform.BatteryReader
import com.c0d3h01.androidtweaker.core.platform.UsageReader
import com.c0d3h01.androidtweaker.core.shell.ShellAccess
import com.c0d3h01.androidtweaker.domain.battery.AppUsage
import com.c0d3h01.androidtweaker.domain.battery.BatteryCodec
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatterySettings
import com.c0d3h01.androidtweaker.domain.battery.ScreenStats
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthEstimate
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.drainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateHealth
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateRemaining
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.battery.analysis.screenStatsOf
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BatteryUiState(
  val reading: BatteryReading? = null,
  val settings: BatterySettings = BatterySettings(),
  val monitor: MonitorStatus = MonitorStatus.STOPPED,
  val samples: List<BatterySample> = emptyList(),
  val sessions: List<BatterySession> = emptyList(),
  val health: HealthEstimate? = null,
  val screen: ScreenStats? = null,
  val remainingMs: Long? = null,
  val toFullMs: Long? = null,
  val drainOn: Float? = null,
  val drainOff: Float? = null,
  /** First estimates that still settle. */
  val drainOnRough: Boolean = false,
  val drainOffRough: Boolean = false,
  val apps: List<AppUsage> = emptyList(),
  val usageAccess: Boolean = false,
)

private data class Past(val samples: List<BatterySample>, val sessions: List<BatterySession>, val screen: ScreenStats, val drain: DrainRates)

@HiltViewModel
class BatteryViewModel @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val reader: BatteryReader,
  private val history: BatteryHistoryRepository,
  private val settings: BatterySettingsStore,
  private val monitor: MonitorLauncher,
  private val usage: UsageReader,
  private val catalog: AppCatalog,
  private val shell: ShellAccess,
  @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel(), BatteryActions {
  /** Polls only while the screen collects (WhileSubscribed), so leaving the tab stops reads. */
  private val live = flow {
    var reads = 0
    while (true) {
      emit(runCatching { reader.read() }.getOrNull())
      delay(BatteryReader.pauseAfter(++reads, 2_000))
    }
  }.flowOn(io)

  private val apps = MutableStateFlow<List<AppUsage>>(emptyList())
  private val access = MutableStateFlow(usage.hasAccess())

  /** Changes about once a minute, so it is worked out apart from the live values and off the main thread. */
  private val past = combine(history.samples, history.sessions) { samples, sessions ->
    val now = System.currentTimeMillis()
    Past(samples, sessions, screenStatsOf(sessions.filter { it.end >= now - 7 * DAY }), drainRates(samples, now))
  }.flowOn(Dispatchers.Default)

  val state: StateFlow<BatteryUiState> = combine(live, settings.data, monitor.status, past) { reading, settings, status, past ->
    val drain = past.drain.refinedBy(reading?.live)
    BatteryUiState(
      reading = reading,
      settings = settings,
      monitor = status,
      samples = past.samples,
      sessions = past.sessions,
      health = reading?.let {
        estimateHealth(past.sessions, it.designMah, it.fullMah, it.cycles, it.live?.takeIf { live -> live.capacityForHealth }?.capacityMah)
      },
      screen = past.screen,
      remainingMs = reading?.let { estimateRemaining(past.drain, it) },
      toFullMs = reading?.let(::estimateToFull),
      drainOn = drain.screenOn,
      drainOff = drain.screenOff,
      drainOnRough = drain.screenOnRough,
      drainOffRough = drain.screenOffRough,
    )
  }.combine(apps) { s, a -> s.copy(apps = a) }
    .combine(access) { s, a -> s.copy(usageAccess = a) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatteryUiState())

  override fun refreshUsage() {
    viewModelScope.launch {
      access.value = usage.hasAccess()
      if (!access.value) return@launch
      apps.value = withContext(io) {
        usage.apps(history.sessionsNow().lastOrNull { it.charging }?.end ?: (System.currentTimeMillis() - 6 * HOUR))
      }
    }
  }

  override fun openUsageAccess() {
    viewModelScope.launch { if (usage.request(shell)) refreshUsage() }
  }

  override fun openAppInfo() = usage.openAppInfo()

  override fun icon(packageName: String): Drawable? = catalog.icon(packageName)

  override fun setMonitoring(on: Boolean) {
    viewModelScope.launch { if (on) monitor.enable() else monitor.disable() }
  }

  override fun update(change: (BatterySettings) -> BatterySettings) {
    viewModelScope.launch { settings.update { change(it).sanitized() } }
  }

  override fun deleteHistory() {
    viewModelScope.launch { history.clear() }
  }

  override fun exportCsv(title: String) {
    viewModelScope.launch {
      val csv = withContext(io) { BatteryCodec.csv(history.sessionsNow(), history.samplesNow()) }
      Sharing.shareText(context, "androidtweaker-export.csv", "text/csv", csv, title)
    }
  }

  override fun exportBackup(title: String) {
    viewModelScope.launch {
      val json = withContext(io) {
        BatteryCodec.backup(settings.current(), history.samplesNow(), history.sessionsNow(), System.currentTimeMillis())
      }
      Sharing.shareText(context, "androidtweaker-backup.json", "application/json", json, title)
    }
  }

  private companion object {
    const val HOUR = 3_600_000L
    const val DAY = 24 * HOUR
  }
}

/** Everything the battery screens can ask for; the ViewModel implements it, previews fake it. */
interface BatteryActions {
  fun refreshUsage()
  fun openUsageAccess()
  fun openAppInfo()
  fun setMonitoring(on: Boolean)
  fun update(change: (BatterySettings) -> BatterySettings)
  fun deleteHistory()
  fun exportCsv(title: String)
  fun exportBackup(title: String)
  fun icon(packageName: String): Drawable?
}
