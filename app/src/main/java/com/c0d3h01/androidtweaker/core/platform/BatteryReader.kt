package com.c0d3h01.androidtweaker.core.platform

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.batteryTempFromTenths
import com.c0d3h01.androidtweaker.domain.battery.meter.BatteryMeter
import com.c0d3h01.androidtweaker.domain.battery.meter.RawBattery
import com.c0d3h01.androidtweaker.domain.battery.meter.SteadyDrain
import com.c0d3h01.androidtweaker.domain.battery.resolveBatteryVoltageMv
import com.c0d3h01.androidtweaker.domain.battery.toEnergyCapacity
import com.c0d3h01.androidtweaker.domain.battery.toMahCapacity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser

/** Directly readable power-supply nodes; never requests a privileged shell. */
class BatterySensors(
  private val read: (String) -> String? = { path -> runCatching { File(path).readText() }.getOrNull() },
) {
  private val supplies = listOf("/sys/class/power_supply/battery", "/sys/class/power_supply/bms")

  fun text(name: String): String? =
    supplies.asSequence().mapNotNull { read("$it/$name")?.trim()?.takeIf(String::isNotEmpty) }.firstOrNull()

  fun long(name: String): Long? = text(name)?.toLongOrNull()

  fun longs(name: String): List<Long> = supplies.mapNotNull { read("$it/$name")?.trim()?.toLongOrNull() }
}

/**
 * Normalises framework battery APIs plus readable sysfs into one [BatteryReading]. Every
 * reading also feeds the [BatteryMeter], so all screens and the monitor share what it learned.
 */
@Singleton
class BatteryReader @Inject constructor(@param:ApplicationContext private val context: Context) {
  private val sensors = BatterySensors()
  private val meter = BatteryMeter()
  private val steady = SteadyDrain()
  private val manager get() = context.getSystemService(BatteryManager::class.java)

  fun read(): BatteryReading {
    val bm = manager
    val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val plugged = when (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)) {
      BatteryManager.BATTERY_PLUGGED_AC -> Plugged.AC
      BatteryManager.BATTERY_PLUGGED_USB -> Plugged.USB
      BatteryManager.BATTERY_PLUGGED_WIRELESS -> Plugged.WIRELESS
      BatteryManager.BATTERY_PLUGGED_DOCK -> Plugged.DOCK
      else -> Plugged.NONE
    }
    val status = when (sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
      BatteryManager.BATTERY_STATUS_CHARGING -> BatteryStatus.CHARGING
      BatteryManager.BATTERY_STATUS_DISCHARGING -> BatteryStatus.DISCHARGING
      BatteryManager.BATTERY_STATUS_FULL -> BatteryStatus.FULL
      BatteryManager.BATTERY_STATUS_NOT_CHARGING -> BatteryStatus.IDLE
      else -> BatteryStatus.UNKNOWN
    }
    val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
      ?: sticky?.let {
        val raw = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (scale > 0 && raw in 0..scale) (raw * 100f / scale).roundToInt() else null
      }
    val broadcastVoltage = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
    val voltage = broadcastVoltage?.takeIf { it > 1_000 } ?: resolveBatteryVoltageMv(broadcastVoltage, sensors.longs("voltage_now"))
    val temp = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
      ?.toLong()?.let(::batteryTempFromTenths)
      ?: sensors.longs("temp").firstNotNullOfOrNull(::batteryTempFromTenths)
    val full = sensors.long("charge_full")?.toMahCapacity() ?: sensors.long("energy_full")?.toEnergyCapacity(voltage)
    val screenOn = context.getSystemService(PowerManager::class.java)?.isInteractive ?: true
    val design = designCapacity()
    val current = bm?.property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    val metered = meter.add(
      RawBattery(
        elapsedMs = SystemClock.elapsedRealtime(),
        level = level,
        status = status,
        plugged = plugged,
        screenOn = screenOn,
        currentNow = current,
        currentSysfs = if (current == null || current == 0L) sensors.longs("current_now") else emptyList(),
        currentAverage = bm?.property(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
        counter = bm?.property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 } ?: sensors.long("charge_counter"),
        designMah = design,
        fullMah = full,
      ),
    )
    val perHour = steady.add(SystemClock.elapsedRealtime(), metered.live.nowPerHour, plugged != Plugged.NONE)
    return BatteryReading(
      at = System.currentTimeMillis(),
      level = level,
      status = status,
      plugged = plugged,
      currentMa = metered.currentMa,
      voltageMv = voltage,
      tempC = temp,
      chargeCounterUah = metered.chargeCounterUah,
      designMah = design,
      fullMah = full?.takeIf { it > 0 },
      cycles = sensors.long("cycle_count")?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
        ?: sticky?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 },
      health = sensors.text("health"),
      screenOn = screenOn,
      live = metered.live.copy(nowPerHour = perHour.takeIf { screenOn }),
      systemToFullMs = if (status == BatteryStatus.CHARGING && Build.VERSION.SDK_INT >= 28) {
        runCatching { bm?.computeChargeTimeRemaining() }.getOrNull()?.takeIf { it > 0 }
      } else null,
    )
  }

  /** Null where the phone doesn't support the property. */
  private fun BatteryManager.property(id: Int): Long? = getIntProperty(id).takeUnless { it == Int.MIN_VALUE }?.toLong()

  private val design by lazy(::findDesignCapacity)

  /** Design capacity from the kernel, the phone's power profile, the framework, or nothing. */
  fun designCapacity(): Int? = design

  private fun findDesignCapacity(): Int? =
    sensors.long("charge_full_design")?.toMahCapacity()
      ?: sensors.long("energy_full_design")?.let { raw ->
        val mv = sensors.long("voltage_now")?.let { if (it > 10_000) it / 1000 else it }
        mv?.let { (raw / it).toInt().takeIf { mah -> mah in 1_000..20_000 } }
      }
      ?: runCatching(::profileCapacity).getOrNull()
      ?: runCatching {
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("config_batteryCapacity", "integer", "android")
        if (id != 0) context.resources.getInteger(id).takeIf { it in 1_000..20_000 } else null
      }.getOrNull()

  /** The manufacturer's power profile is a system resource that any app may read. */
  private fun profileCapacity(): Int? {
    @Suppress("DiscouragedApi")
    val id = context.resources.getIdentifier("power_profile", "xml", "android")
    if (id == 0) return null
    context.resources.getXml(id).use { xml ->
      while (xml.next() != XmlPullParser.END_DOCUMENT) {
        if (xml.eventType != XmlPullParser.START_TAG || xml.getAttributeValue(null, "name") != "battery.capacity") continue
        // Android's own placeholder is 1000.
        return xml.nextText().trim().toDoubleOrNull()?.roundToInt()?.takeIf { it in 1_001..20_000 }
      }
    }
    return null
  }

  companion object {
    private const val FIRST_READS = 5

    /** Screens read faster at first, so that the drain shows after two seconds. */
    fun pauseAfter(reads: Int, usualMs: Long): Long = if (reads < FIRST_READS) 500L else usualMs

    fun deepSleepNow(): Long = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()).coerceAtLeast(0)
  }
}
