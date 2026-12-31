package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

@Serializable
private data class Backup(val settings: BatterySettings, val samples: List<BatterySample>, val sessions: List<BatterySession>, val created: Long)

@Serializable
private data class Table(val sessions: List<BatterySession>, val samples: List<BatterySample>)

/**
 * The compact JSON format of version 2 and of backups, and CSV. A damaged entry is skipped, never
 * fatal. The work is done in Rust, in `measure/src/history.rs`.
 */
object BatteryCodec {
  fun decodeSettings(raw: String?): BatterySettings = raw.orEmpty().asked("decodeSettings")

  fun decodeSamples(raw: String?): List<BatterySample> = raw.orEmpty().asked("decodeSamples")

  fun decodeSessions(raw: String?): List<BatterySession> = raw.orEmpty().asked("decodeSessions")

  fun backup(settings: BatterySettings, samples: List<BatterySample>, sessions: List<BatterySession>, created: Long): String =
    Backup(settings, samples, sessions, created).asked("backup")

  fun csv(sessions: List<BatterySession>, samples: List<BatterySample>): String = Table(sessions, samples).asked("csv")
}
