package com.c0d3h01.androidtweaker.core.data.history

import android.content.Context
import com.c0d3h01.androidtweaker.domain.battery.BatteryCodec
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.analysis.DRAIN_WINDOW_MS
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.drainRates
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Battery samples (24 h ring) and charge/discharge sessions. Writes are rare
 * single-row inserts, replacing the 2.x pattern of rewriting a JSON blob.
 */
@Singleton
class BatteryHistoryRepository @Inject constructor(
  @param:ApplicationContext private val context: Context,
  private val dao: BatteryHistoryDao,
) {
  private val importLock = Mutex()
  @Volatile private var imported = false

  val samples: Flow<List<BatterySample>> =
    dao.samples().onStart { importLegacy() }.map { list -> list.map(SampleEntity::toModel) }

  val sessions: Flow<List<BatterySession>> =
    dao.sessions().onStart { importLegacy() }.map { list -> list.map(SessionEntity::toModel) }

  suspend fun samplesNow(): List<BatterySample> {
    importLegacy()
    return dao.samplesNow().map(SampleEntity::toModel)
  }

  suspend fun sessionsNow(): List<BatterySession> {
    importLegacy()
    return dao.sessionsNow().map(SessionEntity::toModel)
  }

  suspend fun samplesSince(since: Long): List<BatterySample> {
    importLegacy()
    return dao.samplesSince(since).map(SampleEntity::toModel)
  }

  /** The measured drain, renewed with every sample. */
  val drain: Flow<DrainRates> = samples.map { drainRates(it, System.currentTimeMillis()) }.distinctUntilChanged().flowOn(Dispatchers.Default)

  suspend fun drainNow(now: Long): DrainRates = drainRates(samplesSince(now - DRAIN_WINDOW_MS), now)

  /** Same density rule as 2.x: state changes always land, otherwise one row per 20 s. */
  suspend fun addSample(sample: BatterySample) {
    importLegacy()
    val last = dao.lastSample()
    if (last != null) {
      val elapsed = sample.at - last.at
      if (elapsed <= 0L || (elapsed < 20_000L && last.charging == sample.charging && last.screenOn == sample.screenOn)) return
    }
    dao.insertSamples(listOf(SampleEntity.of(sample)))
    dao.pruneSamples(cutoff = sample.at - DAY_MS, keep = MAX_SAMPLES)
  }

  suspend fun addSession(session: BatterySession) {
    importLegacy()
    dao.insertSessions(listOf(SessionEntity.of(session)))
    dao.pruneSessions(MAX_SESSIONS)
  }

  suspend fun clear() {
    importLegacy()
    dao.clear()
  }

  /** Moves the 2.x JSON history out of the `battery` preferences file exactly once. */
  private suspend fun importLegacy() {
    if (imported) return
    importLock.withLock {
      if (imported) return
      val prefs = context.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
      if (prefs.contains(KEY_SAMPLES) || prefs.contains(KEY_SESSIONS)) {
        val samples = BatteryCodec.decodeSamples(prefs.getString(KEY_SAMPLES, null))
        val sessions = BatteryCodec.decodeSessions(prefs.getString(KEY_SESSIONS, null))
        dao.insertSamples(samples.map(SampleEntity::of))
        dao.insertSessions(sessions.map(SessionEntity::of))
        prefs.edit().remove(KEY_SAMPLES).remove(KEY_SESSIONS).commit()
      }
      imported = true
    }
  }

  companion object {
    const val LEGACY_FILE = "battery"
    private const val KEY_SAMPLES = "samples"
    private const val KEY_SESSIONS = "sessions"
    private const val DAY_MS = 24 * 3_600_000L
    private const val MAX_SAMPLES = 2_000
    private const val MAX_SESSIONS = 400
  }
}
