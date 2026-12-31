package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.access.*
import com.c0d3h01.androidtweaker.domain.battery.*
import com.c0d3h01.androidtweaker.domain.battery.analysis.*
import com.c0d3h01.androidtweaker.domain.battery.monitor.*
import com.c0d3h01.androidtweaker.domain.device.*
import com.c0d3h01.androidtweaker.domain.engine.*
import com.c0d3h01.androidtweaker.domain.tuning.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test


class BatteryCodecTest {
  private fun backup(
    settings: BatterySettings = BatterySettings(), samples: List<BatterySample> = emptyList(), sessions: List<BatterySession> = emptyList(),
  ) = Json.parseToJsonElement(BatteryCodec.backup(settings, samples, sessions, created = 0)).jsonObject

  private fun JsonObject.part(name: String) = getValue(name).toString()

  @Test fun legacySettingsKeepDefaultsAndIgnoreUnknownKeys() {
    val settings = BatteryCodec.decodeSettings("""{"monitorEnabled":true,"levelAlarm":90,"future":123}""")
    assertTrue(settings.monitorEnabled)
    assertEquals(90, settings.levelAlarm)
    assertEquals(15, settings.lowLevel)
    assertTrue(settings.notifyHighTemp)
    assertEquals(settings, BatteryCodec.decodeSettings(backup(settings).part("settings")))
  }

  @Test fun invalidSettingsFallBackWithoutCrashing() {
    assertEquals(BatterySettings(), BatteryCodec.decodeSettings(null))
    assertEquals(BatterySettings(), BatteryCodec.decodeSettings("not-json"))
    val settings = BatteryCodec.decodeSettings("""{"refreshSeconds":1,"lowLevel":90,"highTempC":99}""")
    assertEquals(2, settings.refreshSeconds)
    assertEquals(50, settings.lowLevel)
    assertEquals(70, settings.highTempC)
  }

  @Test fun compactSamplesPreserveUnknownSensorsAndRoundTrip() {
    val raw = """[{"t":1000,"l":42,"g":false,"s":true,"future":123},{"t":2000,"l":43,"c":30.5,"i":-100,"v":4000,"g":true,"s":false}]"""
    val samples = BatteryCodec.decodeSamples(raw)
    assertEquals(2, samples.size)
    assertNull(samples.first().tempC)
    assertNull(samples.first().currentMa)
    assertNull(samples.first().voltageMv)
    assertEquals(-100, samples.last().currentMa)
    assertEquals(samples, BatteryCodec.decodeSamples(backup(samples = samples).part("samples")))
  }

  @Test fun legacySessionsPreserveFieldsAndUnknownChargerFallsBack() {
    val raw = """[{"a":1000,"b":61000,"c":true,"d":20,"e":40,"f":800,"g":10.5,"h":35.5,"i":"AC","j":95,"k":4000,"l":10000,"m":50000,"n":30000},{"a":70000,"b":130000,"g":0,"i":"FUTURE"}]"""
    val sessions = BatteryCodec.decodeSessions(raw)
    assertEquals(2, sessions.size)
    assertEquals(800, sessions.first().addedMah)
    assertEquals(4000, sessions.first().capacityMah)
    assertEquals(30000L, sessions.first().deepSleepMs)
    assertEquals(Plugged.NONE, sessions.last().charger)
    assertNull(sessions.last().capacityMah)
    assertNull(sessions.last().peakTempC)
    assertEquals(sessions, BatteryCodec.decodeSessions(backup(sessions = sessions).part("sessions")))
  }
}

class BatteryBackupTest {
  @Test fun backupIsVersionOneAndRoundTrips() {
    val sample = BatterySample(1, 50, 30f, -200, 4000, charging = false, screenOn = true)
    val raw = BatteryCodec.backup(BatterySettings(monitorEnabled = true), listOf(sample), emptyList(), created = 7)
    val root = kotlinx.serialization.json.Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonObject
    assertEquals("1", root["version"].toString())
    assertEquals(listOf(sample), BatteryCodec.decodeSamples(root["samples"].toString()))
    assertTrue(BatteryCodec.decodeSettings(root["settings"].toString()).monitorEnabled)
  }

  @Test fun csvKeepsTheExistingHeaders() {
    val csv = BatteryCodec.csv(emptyList(), listOf(BatterySample(5, 40, null, null, null, true, false)))
    assertTrue(csv.startsWith("kind,start,end,charging"))
    assertTrue(csv.contains("time,level,temp_c,current_ma,voltage_mv,charging,screen_on\nsample,5,40,,,,true,false"))
  }
}
