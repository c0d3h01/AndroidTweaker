package com.c0d3h01.androidtweaker.core.notify

import android.app.Application
import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatterySession
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.StatusIconStyle
import com.c0d3h01.androidtweaker.domain.battery.analysis.DrainRates
import com.c0d3h01.androidtweaker.domain.battery.meter.LiveMeasure
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class BatteryNotifierTest {
  private val notifier = BatteryNotifier(ApplicationProvider.getApplicationContext())
  private val minute = 60_000L

  private fun reading(charging: Boolean) = BatteryReading(
    at = 0, level = 76, status = if (charging) BatteryStatus.CHARGING else BatteryStatus.DISCHARGING,
    plugged = if (charging) Plugged.AC else Plugged.NONE, currentMa = if (charging) 2400 else -500, voltageMv = 4000,
    tempC = 31.2f, chargeCounterUah = 3_800_000, designMah = 5000, fullMah = null, cycles = 212, health = null, screenOn = true,
  )

  private fun session(charging: Boolean) = BatterySession(
    start = 0, end = 190 * minute, charging = charging, startLevel = if (charging) 40 else 90, endLevel = 76, addedMah = 1800,
    peakPowerW = 27f, peakTempC = 38f, charger = Plugged.AC, quality = 0, capacityMah = null,
    screenOnMs = 100 * minute, screenOffMs = 90 * minute, deepSleepMs = 50 * minute,
  )

  private fun lines(notification: Notification) =
    notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().replace('\u00a0', ' ').lines()

  @Test fun openedOnBatteryItShowsTheWholePicture() {
    val shown = notifier.monitor(reading(charging = false), StatusIconStyle.OFF, DrainRates(9.5f, 0.6f), session(charging = false))
    assertEquals(
      listOf(
        "About 8h 00m left",
        "2.0 W · -500 mA · 4.00 V · 31.2 °C",
        "3,800 mAh in the battery · 212 cycles",
        "Drain 9.5%/h screen on · 0.6%/h screen off",
        "Last 3h 10m: −14% · screen on 1h 40m · deep sleep 50m",
      ),
      lines(shown),
    )
  }

  @Test fun aFirstEstimateShowsAtOnceAndIsMarked() {
    val fresh = reading(charging = false).copy(live = LiveMeasure(averageMa = -500, nowPerHour = 10f))
    val shown = lines(notifier.monitor(fresh, StatusIconStyle.OFF, DrainRates(), null))
    assertEquals("About 7h 36m left", shown.first())
    assertEquals("Drain ≈10.0%/h screen on", shown.last())
  }

  @Test fun openedOnTheChargerItShowsTheCharge() {
    val shown = notifier.monitor(reading(charging = true), StatusIconStyle.OFF, DrainRates(9.5f, 0.6f), session(charging = true))
    assertEquals("9.6 W · +2400 mA · 4.00 V · 31.2 °C · AC charger", lines(shown)[1])
    assertEquals("Last 3h 10m: +36% · 1,800 mAh added · peak 27.0 W, 38.0 °C", lines(shown).last())
  }

  @Test fun anUnchangedLevelHasNoSign() {
    val shown = notifier.monitor(reading(charging = false), StatusIconStyle.OFF, DrainRates(), session(charging = false).copy(endLevel = 90))
    assertEquals("Last 3h 10m: 0% · screen on 1h 40m · deep sleep 50m", lines(shown).last())
  }

  /** Android 12 and newer show a progress bar in place of the text. */
  @Test fun closedItStillShowsTheReadings() {
    val extras = notifier.monitor(reading(charging = false), StatusIconStyle.OFF, DrainRates(9.5f, 0.6f), null).extras
    assertEquals("About 8h 00m left · 2.0 W · 31.2 °C", extras.getCharSequence(Notification.EXTRA_TEXT).toString().replace('\u00a0', ' '))
    assertEquals(0, extras.getInt(Notification.EXTRA_PROGRESS_MAX))
  }

  /** Many phones hide some of these; a dash for each would only be noise. */
  @Test fun whatThePhoneHidesIsLeftOut() {
    val bare = reading(charging = false).copy(currentMa = null, voltageMv = null, tempC = null, chargeCounterUah = null, cycles = null)
    assertEquals(listOf("Measuring drain…"), lines(notifier.monitor(bare, StatusIconStyle.OFF, DrainRates(), null)))
  }
}
