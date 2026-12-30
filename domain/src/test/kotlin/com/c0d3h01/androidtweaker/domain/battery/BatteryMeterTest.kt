package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.analysis.HealthConfidence
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateHealth
import com.c0d3h01.androidtweaker.domain.battery.analysis.estimateToFull
import com.c0d3h01.androidtweaker.domain.battery.meter.BatteryMeter
import com.c0d3h01.androidtweaker.domain.battery.meter.CountedDrain
import com.c0d3h01.androidtweaker.domain.battery.meter.LiveMeasure
import com.c0d3h01.androidtweaker.domain.battery.meter.Metered
import com.c0d3h01.androidtweaker.domain.battery.meter.RawBattery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin

class BatteryMeterTest {
  /** How a phone model reports its battery. The truth is a known load on a known capacity. */
  private class Phone(
    val fullMah: Double = 4_500.0,
    val unit: Int = 1_000,
    val sign: Int = 1,
    val counterStepUah: Long? = 1_000,
    val designMah: Int? = 5_000,
    var chargeUah: Double = fullMah * 1_000 * 0.8,
  ) {
    val meter = BatteryMeter()
    var at = 0L
    var usedUah = 0.0
    var hours = 0.0

    /** The load swings by 40% around [ma], as real use does. */
    fun run(ms: Long, every: Long, ma: Int, screenOn: Boolean = true): Metered {
      lateinit var last: Metered
      val end = at + ms
      while (true) {
        last = meter.add(read(-ma * (1 + 0.4 * sin(at / 7_000.0)), screenOn))
        if (at >= end) return last
        var left = every
        while (left > 0) {
          val dt = minOf(left, 100L)
          val part = ma * (1 + 0.4 * sin(at / 7_000.0)) * 1_000 * dt / 3_600_000
          chargeUah -= part
          usedUah += part
          hours += dt / 3_600_000.0
          at += dt
          left -= dt
        }
      }
    }

    fun read(ma: Double, screenOn: Boolean) = RawBattery(
      elapsedMs = at, level = ceil(chargeUah / fullMah / 10).toInt(), status = BatteryStatus.DISCHARGING, plugged = Plugged.NONE,
      screenOn = screenOn, currentNow = (ma * unit * sign).toLong(),
      counter = counterStepUah?.let { (chargeUah / it).toLong() * it }, designMah = designMah,
    )

    val truth get() = usedUah / hours / fullMah / 10
  }

  private fun off(expected: Double, actual: Float?) = abs(actual!! - expected) / expected

  private fun raw(
    current: Long?, screenOn: Boolean = true, plugged: Plugged = Plugged.NONE, level: Int = 50, at: Long = 0, sysfs: List<Long> = emptyList(),
    average: Long? = null, status: BatteryStatus = if (plugged == Plugged.NONE) BatteryStatus.DISCHARGING else BatteryStatus.CHARGING,
  ) = RawBattery(at, level, status, plugged, screenOn, current, sysfs, average)

  @Test fun everyWayToReportCurrentGivesTheSameReading() {
    for (unit in listOf(1, 1_000)) for (sign in listOf(1, -1)) {
      assertEquals("unit $unit, sign $sign", -450, BatteryMeter().add(raw(-450L * unit * sign)).currentMa)
    }
  }

  @Test fun chargingIsPositiveOnEveryPhone() {
    // Correct, inverted, and phones that never use a sign.
    for ((drain, charge) in listOf(-450_000L to 2_000_000L, 450_000L to -2_000_000L, 450_000L to 2_000_000L)) {
      val meter = BatteryMeter()
      meter.add(raw(drain))
      assertEquals(2_000, meter.add(raw(charge, plugged = Plugged.AC, at = 1_000)).currentMa)
    }
  }

  @Test fun aChargerThatIsTooWeakStaysNegative() {
    val meter = BatteryMeter()
    meter.add(raw(-450_000))
    val reading = meter.add(raw(-300_000, plugged = Plugged.USB, at = 1_000))
    assertEquals(-300, reading.currentMa)
  }

  @Test fun theChargersCurrentIsNotTakenForDrainAfterUnplugging() {
    val meter = BatteryMeter()
    meter.add(raw(-450_000))
    meter.add(raw(3_000_000, plugged = Plugged.AC, at = 1_000))
    assertNull(meter.add(raw(3_000_000, at = 2_000)).currentMa)
    assertEquals(-450, meter.add(raw(-450_000, at = 3_000)).live.averageMa)
  }

  @Test fun aSmallCurrentWhileAsleepIsNoProofOfMilliamps() {
    val meter = BatteryMeter()
    assertEquals(-6, meter.add(raw(-6_000, screenOn = false)).currentMa)
    assertEquals(-450, meter.add(raw(-450_000, at = 1_000)).currentMa)
    assertEquals(-6, meter.add(raw(-6_000, at = 2_000)).currentMa)
  }

  @Test fun aWrongGuessIsCorrectedAndForgotten() {
    val meter = BatteryMeter()
    meter.add(raw(-6_000))
    val next = meter.add(raw(-450_000, at = 1_000))
    assertEquals(-450, next.currentMa)
    assertEquals(-450, next.live.averageMa)
  }

  @Test fun zeroFallsBackToWhatElseThePhoneOffers() {
    assertEquals(-650, BatteryMeter().add(raw(0, sysfs = listOf(0, -650_000), average = -500_000)).currentMa)
    assertEquals(-500, BatteryMeter().add(raw(null, average = -500_000)).currentMa)
    assertNull(BatteryMeter().add(raw(0, sysfs = listOf(0), average = 0)).currentMa)
    assertEquals(0, BatteryMeter().add(raw(0, plugged = Plugged.AC, status = BatteryStatus.FULL)).currentMa)
  }

  @Test fun drainShowsWithinSecondsOnEveryPhone() {
    for (unit in listOf(1, 1_000)) for (sign in listOf(1, -1)) {
      val phone = Phone(unit = unit, sign = sign)
      val rates = DrainRates().refinedBy(phone.run(ms = 2_000, every = 500, ma = 600).live)
      assertTrue(rates.screenOnRough)
      // The capacity is known; the load of the next hour isn't.
      assertTrue("${rates.screenOn} of ${phone.truth}", off(phone.truth, rates.screenOn) < 0.05)
    }
  }

  @Test fun theChargeCounterIsExactAfterTenMinutes() {
    for (step in listOf(500L, 1_000L, 4_500L)) {
      val phone = Phone(counterStepUah = step)
      val rates = DrainRates().refinedBy(phone.run(ms = 10 * 60_000, every = 15_000, ma = 600).live)
      assertFalse(rates.screenOnRough)
      assertTrue("step $step: ${rates.screenOn} of ${phone.truth}", off(phone.truth, rates.screenOn) < 0.05)
    }
  }

  @Test fun sleepIsMeasuredFromTheCounterAlone() {
    val phone = Phone()
    phone.run(ms = 60_000, every = 2_000, ma = 500)
    phone.usedUah = 0.0
    phone.hours = 0.0
    // Awake for the reading, the phone draws far more than while it sleeps.
    phone.meter.add(phone.read(-300.0, screenOn = false))
    val asleep = phone.run(ms = 2 * 3_600_000, every = 3_600_000, ma = 25, screenOn = false)
    val rates = DrainRates().refinedBy(asleep.live)
    assertFalse(rates.screenOffRough)
    assertTrue("${rates.screenOff} of ${phone.truth}", off(phone.truth, rates.screenOff) < 0.05)
  }

  @Test fun aCounterThatOnlyFollowsTheLevelClaimsNothingEarly() {
    val phone = Phone(counterStepUah = 45_000)
    val early = phone.run(ms = 5 * 60_000, every = 15_000, ma = 600).live
    assertNull(early.screenOn)
    assertFalse(early.capacityForHealth)
  }

  @Test fun withoutACounterTheCurrentAndDesignCapacityHaveToDo() {
    val live = Phone(counterStepUah = null).run(ms = 2_000, every = 500, ma = 600).live
    assertNull(live.screenOn)
    assertNotNull(live.nowPerHour)
    val blind = Phone(counterStepUah = null, designMah = null).run(ms = 2_000, every = 500, ma = 600).live
    assertNull(blind.nowPerHour)
  }

  @Test fun timeOnTheChargerIsLeftOut() {
    val phone = Phone()
    phone.run(ms = 10 * 60_000, every = 15_000, ma = 600)
    val before = phone.run(ms = 0, every = 1, ma = 600).live.screenOn!!
    val meter = phone.meter
    val plugged = phone.read(2_000.0, true).copy(plugged = Plugged.AC, status = BatteryStatus.CHARGING)
    meter.add(plugged.copy(elapsedMs = phone.at + 1_000))
    phone.at += 1_800_000
    phone.chargeUah += 400_000
    val after = meter.add(phone.read(-600.0, true)).live.screenOn!!
    assertEquals(before.ms, after.ms)
    assertEquals(before.perHour, after.perHour, 0.2f)
  }

  @Test fun capacityComesFromTheChargeInTheBattery() {
    val live = Phone().run(ms = 60_000, every = 2_000, ma = 600).live
    assertTrue(live.capacityForHealth)
    assertEquals(4_500f, live.capacityMah!!.toFloat(), 4_500 * 0.015f)
    val health = estimateHealth(emptyList(), 5_000, null, null, live.capacityMah)
    assertEquals(HealthConfidence.APPROXIMATE, health.confidence)
    assertEquals(90f, health.percent!!.toFloat(), 2f)
  }

  @Test fun milliampHourCountersAreRecognised() {
    val live = BatteryMeter().add(raw(-450_000).copy(counter = 2_250, designMah = 5_000))
    assertEquals(2_250_000L, live.chargeCounterUah)
    assertEquals(4_500, live.live.capacityMah)
    assertNull(BatteryMeter().add(raw(-450_000).copy(counter = 90, designMah = 5_000)).live.capacityMah)
  }

  @Test fun aLongLevelHistoryBeatsAFewMinutesOfCounting() {
    val live = LiveMeasure(nowPerHour = 20f, screenOn = CountedDrain(15f, 0.05f, 4 * 60_000))
    assertEquals(DrainRates(8f), DrainRates(8f).refinedBy(live))
    assertEquals(DrainRates(15f), DrainRates(8f, screenOnRough = true).refinedBy(live))
    assertEquals(DrainRates(20f, null, true), DrainRates().refinedBy(live.copy(screenOn = null)))
    assertEquals(15f, DrainRates(8f).refinedBy(live.copy(screenOn = CountedDrain(15f, 0.05f, 11 * 60_000))).screenOn)
  }

  @Test fun timeToFullPrefersAndroidAndNeverPromisesWhileDraining() {
    val reading = BatteryReading(0, 50, BatteryStatus.CHARGING, Plugged.AC, 2_000, 4_000, 30f, null, 4_000, null, null, null, true)
    assertEquals(3_600_000L, estimateToFull(reading))
    assertEquals(5_000_000L, estimateToFull(reading.copy(systemToFullMs = 5_000_000)))
    assertNull(estimateToFull(reading.copy(currentMa = -300)))
  }
}
