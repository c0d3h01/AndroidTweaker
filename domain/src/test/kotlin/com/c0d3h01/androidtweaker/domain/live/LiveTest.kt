package com.c0d3h01.androidtweaker.domain.live

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTest {
  private val line = "cpu=50.0 clock=2841600 heat=86.2 gpu=42.4 gpuclock=587000000 gpuheat=55.0 ram=8000000 free=3000000 fps=59.9"

  @Test fun aLineOfTheEngineBecomesValues() {
    val sample = LiveSample.parse(line)!!.copy(powerW = -3.24f, battery = 18, batteryTemp = 31.4f, network = 2_340_000)
    val shown = Reading.entries.associateWith { it.of(sample)!! }
    assertEquals(
      listOf("60", "50%", "2.84GHz", "86°", "42%", "587MHz", "55°", "63%", "3.2W", "18%", "31°", "2.3MB/s"),
      shown.values.map { it.number + it.unit },
    )
    assertEquals(LiveLevel.HOT, shown.getValue(Reading.CPU_TEMP).level)
    assertEquals(LiveLevel.WARM, shown.getValue(Reading.BATTERY).level)
    assertEquals(LiveLevel.CALM, shown.getValue(Reading.GPU).level)
    assertEquals(0.499f, Reading.FPS.of(sample, screenHz = 120f)!!.share!!, 0.001f)
  }

  @Test fun aWidgetWithButtonsKeepsOneAndIsNoBatteryWidget() {
    val boost = LivePreset.BOOST.look
    assertEquals(boost, boost.with(WidgetAction.MEMORY, false))
    assertEquals(listOf(WidgetAction.GAMING, WidgetAction.MEMORY), boost.with(WidgetAction.GAMING, true).actions)
    assertFalse(boost.copy(readings = listOf(Reading.BATTERY)).batteryOnly)
    val saved = Json.encodeToString(LiveSettings.serializer(), LiveSettings(widgetLook = LivePreset.PANEL.look))
    assertEquals(WidgetAction.entries, Json.decodeFromString(LiveSettings.serializer(), saved).widgetLook.actions)
  }

  @Test fun hiddenValuesStayUnknown() {
    val sample = LiveSample.parse("clock=1800000 ram=10 free=4")!!
    assertNull(Reading.CPU.of(sample))
    assertEquals("60", Reading.RAM.of(sample)!!.number)
    assertNull(LiveSample.parse("sh: dumpsys: not found"))
    assertNull(LiveSample.parse("[exit 1]"))
    assertNull(LiveSample.parse("a=b"))
    assertNull(LiveSample.parse(""))
  }

  @Test fun withoutAccessTheOverlayShowsWhatItCan() {
    val sample = LiveSample.parse("clock=1800000 ram=10 free=4")!!
    assertEquals(listOf(Reading.CPU_CLOCK, Reading.RAM), LiveLook().cells(sample).map { it.reading })
    assertEquals(listOf(Reading.FPS, Reading.CPU_CLOCK, Reading.RAM), LiveLook().cells(sample.copy(fps = 60f)).map { it.reading })
    assertEquals(listOf(Reading.RAM), LiveLook(readings = listOf(Reading.RAM)).cells(sample).map { it.reading })
  }

  @Test fun readingsKeepTheirOrderAndNeverRunOut() {
    val look = LiveLook(readings = listOf(Reading.CPU)).with(Reading.FPS, true).with(Reading.RAM, true)
    assertEquals(listOf(Reading.FPS, Reading.CPU, Reading.RAM), look.readings)
    assertEquals(listOf(Reading.CPU), LiveLook(readings = listOf(Reading.CPU)).with(Reading.CPU, false).readings)
  }

  @Test fun theMainValueStaysFirst() {
    val led = LiveLook(readings = listOf(Reading.CPU, Reading.RAM, Reading.BATTERY)).led(Reading.BATTERY)
    assertEquals(listOf(Reading.BATTERY, Reading.CPU, Reading.RAM), led.readings)
    assertEquals(listOf(Reading.BATTERY, Reading.CPU, Reading.GPU, Reading.RAM), led.with(Reading.GPU, true).readings)
    assertEquals(listOf(Reading.CPU, Reading.RAM), led.with(Reading.BATTERY, false).readings)
  }

  @Test fun aBatteryWidgetNeedsNothingMeasured() {
    assertTrue(LivePreset.entries.filter { it.group == WidgetGroup.BATTERY }.all { it.look.batteryOnly })
    assertFalse(LivePreset.RINGS.look.batteryOnly)
    // A battery widget that Android just added starts as the flower, whatever was designed last.
    assertEquals(LivePreset.FLOWER.look, LiveSettings().adopt(listOf(7), LivePreset.FLOWER.look).lookOf(7))
  }

  @Test fun theOverlayDecidesHowOftenThePhoneIsRead() {
    assertFalse(LiveSettings().active)
    assertTrue(LiveSettings(widgetSeconds = 15).active)
    assertEquals(15_000L, LiveSettings(widgetSeconds = 15).readEveryMs)
    assertEquals(500L, LiveSettings(overlay = true, intervalMs = 500, widgetSeconds = 15).readEveryMs)
  }

  @Test fun settingsSurviveSavingAndNonsense() {
    val saved = LiveSettings(overlay = true, x = 5000, overlayLook = LiveLook(size = 9, opacity = 400, readings = emptyList()))
    val back = Json.decodeFromString(LiveSettings.serializer(), Json.encodeToString(LiveSettings.serializer(), saved)).sanitized()
    assertEquals(1000, back.x)
    assertEquals(60, back.overlayLook.size)
    assertEquals(100, back.overlayLook.opacity)
    assertEquals(LiveLook().readings, back.overlayLook.readings)
  }

  @Test fun everyWidgetKeepsItsOwnLook() {
    val red = LiveLook(color = LiveColor.RED)
    val before = LiveSettings().adopt(listOf(1, 2)).withLook(1, red).withLook(null, LivePreset.PULSE.look)
    assertEquals(red, before.lookOf(1))
    assertEquals(LivePreset.RINGS.look, before.lookOf(2))
    val after = before.adopt(listOf(1, 2, 3))
    assertEquals(listOf(red, LivePreset.RINGS.look, LivePreset.PULSE.look), listOf(1, 2, 3).map(after::lookOf))
    assertEquals(red, after.renumbered(mapOf(1 to 2, 2 to 1)).lookOf(2))
    assertEquals(after, Json.decodeFromString(LiveSettings.serializer(), Json.encodeToString(LiveSettings.serializer(), after)).sanitized())
  }

  @Test fun theClockFillsUpToTheTopSpeed() {
    assertEquals(0.5f, Reading.CPU_CLOCK.of(LiveSample.parse("clock=1000000 top=2000000")!!)!!.share!!, 0.001f)
    assertNull(Reading.CPU_CLOCK.of(LiveSample.parse("clock=1000000")!!)!!.share)
  }

  @Test fun theHistoryIsAlwaysAsLong() {
    val history = LiveHistory(3)
    history.add(0.1f)
    assertEquals(listOf(null, null, 0.1f), history.all)
    listOf(0.2f, null, 0.4f).forEach(history::add)
    assertEquals(listOf(0.2f, null, 0.4f), history.all)
  }
}
