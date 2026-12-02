package com.c0d3h01.androidtweaker.domain.battery

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * The compact v1 JSON format used by the 2.x preference store and by backups.
 * Decoding is lenient: a damaged entry is skipped, never fatal.
 */
object BatteryCodec {
  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  fun decodeSettings(raw: String?): BatterySettings {
    if (raw.isNullOrBlank()) return BatterySettings()
    val o = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return BatterySettings()
    val d = BatterySettings()
    return BatterySettings(
      monitorEnabled = o.bool("monitorEnabled") ?: d.monitorEnabled,
      refreshSeconds = o.int("refreshSeconds") ?: d.refreshSeconds,
      iconStyle = o.int("iconStyle") ?: d.iconStyle,
      notifyFull = o.bool("notifyFull") ?: d.notifyFull,
      notifyLow = o.bool("notifyLow") ?: d.notifyLow,
      lowLevel = o.int("lowLevel") ?: d.lowLevel,
      notifyLevel = o.bool("notifyLevel") ?: d.notifyLevel,
      levelAlarm = o.int("levelAlarm") ?: d.levelAlarm,
      notifyHighTemp = o.bool("notifyHighTemp") ?: d.notifyHighTemp,
      highTempC = o.int("highTempC") ?: d.highTempC,
      notifyLowTemp = o.bool("notifyLowTemp") ?: d.notifyLowTemp,
      lowTempC = o.int("lowTempC") ?: d.lowTempC,
      chargingSummary = o.bool("chargingSummary") ?: d.chargingSummary,
      overnightReport = o.bool("overnightReport") ?: d.overnightReport,
      weeklySummary = o.bool("weeklySummary") ?: d.weeklySummary,
      anomalyAlert = o.bool("anomalyAlert") ?: d.anomalyAlert,
    ).sanitized()
  }

  fun decodeSamples(raw: String?): List<BatterySample> = array(raw).mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    BatterySample(
      at = o.long("t") ?: return@mapNotNull null,
      level = o.int("l") ?: 0,
      tempC = o.double("c")?.toFloat(),
      currentMa = o.int("i"),
      voltageMv = o.int("v"),
      charging = o.bool("g") ?: false,
      screenOn = o.bool("s") ?: false,
    )
  }

  fun decodeSessions(raw: String?): List<BatterySession> = array(raw).mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    BatterySession(
      start = o.long("a") ?: return@mapNotNull null,
      end = o.long("b") ?: 0,
      charging = o.bool("c") ?: false,
      startLevel = o.int("d") ?: 0,
      endLevel = o.int("e") ?: 0,
      addedMah = o.int("f") ?: 0,
      peakPowerW = o.double("g")?.toFloat() ?: 0f,
      peakTempC = o.double("h")?.toFloat(),
      charger = runCatching { Plugged.valueOf(o.string("i") ?: "NONE") }.getOrDefault(Plugged.NONE),
      quality = o.int("j") ?: 0,
      capacityMah = o.int("k"),
      screenOnMs = o.long("l") ?: 0,
      screenOffMs = o.long("m") ?: 0,
      deepSleepMs = o.long("n") ?: 0,
    )
  }

  fun encodeSettings(s: BatterySettings): JsonObject = buildJsonObject {
    put("monitorEnabled", s.monitorEnabled)
    put("refreshSeconds", s.refreshSeconds)
    put("iconStyle", s.iconStyle)
    put("notifyFull", s.notifyFull)
    put("notifyLow", s.notifyLow)
    put("lowLevel", s.lowLevel)
    put("notifyLevel", s.notifyLevel)
    put("levelAlarm", s.levelAlarm)
    put("notifyHighTemp", s.notifyHighTemp)
    put("highTempC", s.highTempC)
    put("notifyLowTemp", s.notifyLowTemp)
    put("lowTempC", s.lowTempC)
    put("chargingSummary", s.chargingSummary)
    put("overnightReport", s.overnightReport)
    put("weeklySummary", s.weeklySummary)
    put("anomalyAlert", s.anomalyAlert)
  }

  fun encodeSamples(list: List<BatterySample>): JsonArray = buildJsonArray {
    list.forEach { p ->
      add(buildJsonObject {
        put("t", p.at)
        put("l", p.level)
        p.tempC?.let { put("c", it.toDouble()) }
        p.currentMa?.let { put("i", it) }
        p.voltageMv?.let { put("v", it) }
        put("g", p.charging)
        put("s", p.screenOn)
      })
    }
  }

  fun encodeSessions(list: List<BatterySession>): JsonArray = buildJsonArray {
    list.forEach { s ->
      add(buildJsonObject {
        put("a", s.start)
        put("b", s.end)
        put("c", s.charging)
        put("d", s.startLevel)
        put("e", s.endLevel)
        put("f", s.addedMah)
        put("g", s.peakPowerW.toDouble())
        s.peakTempC?.let { put("h", it.toDouble()) }
        put("i", s.charger.name)
        put("j", s.quality)
        s.capacityMah?.let { put("k", it) }
        put("l", s.screenOnMs)
        put("m", s.screenOffMs)
        put("n", s.deepSleepMs)
      })
    }
  }

  /** Backup format version 1. */
  fun backup(settings: BatterySettings, samples: List<BatterySample>, sessions: List<BatterySession>, created: Long): String =
    buildJsonObject {
      put("version", 1)
      put("created", created)
      put("settings", encodeSettings(settings))
      put("samples", encodeSamples(samples))
      put("sessions", encodeSessions(sessions))
    }.toString()

  /**
   * CSV export. The sample header intentionally keeps the 2.x layout, where data
   * rows carry a leading "sample" kind column the header omits.
   */
  fun csv(sessions: List<BatterySession>, samples: List<BatterySample>): String = buildString {
    appendLine("kind,start,end,charging,start_level,end_level,added_mah,peak_power_w,peak_temp_c,quality,screen_on_ms,screen_off_ms,deep_sleep_ms")
    sessions.forEach { s ->
      appendLine(
        listOf(
          "session", s.start, s.end, s.charging, s.startLevel, s.endLevel, s.addedMah,
          String.format(Locale.US, "%.2f", s.peakPowerW),
          s.peakTempC?.let { String.format(Locale.US, "%.1f", it) } ?: "",
          s.quality, s.screenOnMs, s.screenOffMs, s.deepSleepMs,
        ).joinToString(","),
      )
    }
    appendLine()
    appendLine("time,level,temp_c,current_ma,voltage_mv,charging,screen_on")
    samples.forEach { p ->
      appendLine(
        listOf(
          "sample", p.at, p.level,
          p.tempC?.let { String.format(Locale.US, "%.1f", it) } ?: "",
          p.currentMa ?: "", p.voltageMv ?: "", p.charging, p.screenOn,
        ).joinToString(","),
      )
    }
  }

  private fun array(raw: String?): List<JsonElement> =
    if (raw.isNullOrBlank()) emptyList() else runCatching { json.parseToJsonElement(raw).jsonArray.toList() }.getOrDefault(emptyList())

  private fun JsonObject.prim(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
  private fun JsonObject.bool(key: String) = prim(key)?.booleanOrNull
  private fun JsonObject.int(key: String) = prim(key)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
  private fun JsonObject.long(key: String) = prim(key)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
  private fun JsonObject.double(key: String) = prim(key)?.doubleOrNull
  private fun JsonObject.string(key: String) = prim(key)?.takeIf { it.isString }?.content
}
