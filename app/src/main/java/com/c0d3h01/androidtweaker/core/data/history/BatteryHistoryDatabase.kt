package com.c0d3h01.androidtweaker.core.data.history

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.c0d3h01.androidtweaker.domain.battery.BatterySample
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "samples")
data class SampleEntity(
  @PrimaryKey val at: Long,
  val level: Int,
  val tempC: Float?,
  val currentMa: Int?,
  val voltageMv: Int?,
  val charging: Boolean,
  val screenOn: Boolean,
) {
  fun toModel() = BatterySample(at, level, tempC, currentMa, voltageMv, charging, screenOn)

  companion object {
    fun of(s: BatterySample) = SampleEntity(s.at, s.level, s.tempC, s.currentMa, s.voltageMv, s.charging, s.screenOn)
  }
}

@Entity(tableName = "sessions", indices = [Index(value = ["start", "end"], unique = true)])
data class SessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val start: Long,
  val end: Long,
  val charging: Boolean,
  val startLevel: Int,
  val endLevel: Int,
  val addedMah: Int,
  val peakPowerW: Float,
  val peakTempC: Float?,
  val charger: Plugged,
  val quality: Int,
  val capacityMah: Int?,
  val screenOnMs: Long,
  val screenOffMs: Long,
  val deepSleepMs: Long,
) {
  fun toModel() = BatterySession(
    start, end, charging, startLevel, endLevel, addedMah, peakPowerW, peakTempC, charger, quality, capacityMah,
    screenOnMs, screenOffMs, deepSleepMs,
  )

  companion object {
    fun of(s: BatterySession) = SessionEntity(
      start = s.start, end = s.end, charging = s.charging, startLevel = s.startLevel, endLevel = s.endLevel,
      addedMah = s.addedMah, peakPowerW = s.peakPowerW, peakTempC = s.peakTempC, charger = s.charger,
      quality = s.quality, capacityMah = s.capacityMah, screenOnMs = s.screenOnMs, screenOffMs = s.screenOffMs,
      deepSleepMs = s.deepSleepMs,
    )
  }
}

@Dao
interface BatteryHistoryDao {
  @Query("SELECT * FROM samples ORDER BY at")
  fun samples(): Flow<List<SampleEntity>>

  @Query("SELECT * FROM samples ORDER BY at")
  suspend fun samplesNow(): List<SampleEntity>

  @Query("SELECT * FROM samples WHERE at >= :since ORDER BY at")
  suspend fun samplesSince(since: Long): List<SampleEntity>

  @Query("SELECT * FROM samples ORDER BY at DESC LIMIT 1")
  suspend fun lastSample(): SampleEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSamples(samples: List<SampleEntity>)

  @Query("DELETE FROM samples WHERE at < :cutoff OR at <= (SELECT at FROM samples ORDER BY at DESC LIMIT 1 OFFSET :keep)")
  suspend fun pruneSamples(cutoff: Long, keep: Int)

  @Query("SELECT * FROM sessions ORDER BY start")
  fun sessions(): Flow<List<SessionEntity>>

  @Query("SELECT * FROM sessions ORDER BY start")
  suspend fun sessionsNow(): List<SessionEntity>

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertSessions(sessions: List<SessionEntity>)

  @Query("DELETE FROM sessions WHERE id NOT IN (SELECT id FROM sessions ORDER BY start DESC LIMIT :keep)")
  suspend fun pruneSessions(keep: Int)

  @Query("DELETE FROM samples")
  suspend fun clearSamples()

  @Query("DELETE FROM sessions")
  suspend fun clearSessions()

  @Transaction
  suspend fun clear() {
    clearSamples()
    clearSessions()
  }
}

class Converters {
  @TypeConverter fun plugged(value: Plugged): String = value.name

  @TypeConverter fun plugged(value: String): Plugged = runCatching { Plugged.valueOf(value) }.getOrDefault(Plugged.NONE)
}

@Database(entities = [SampleEntity::class, SessionEntity::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class BatteryHistoryDatabase : RoomDatabase() {
  abstract fun dao(): BatteryHistoryDao
}
