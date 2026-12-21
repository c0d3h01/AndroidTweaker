package com.c0d3h01.androidtweaker.core.platform

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import com.c0d3h01.androidtweaker.domain.battery.BatteryReading
import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.battery.batteryCurrentMa
import com.c0d3h01.androidtweaker.domain.battery.batteryTempFromTenths
import com.c0d3h01.androidtweaker.domain.battery.resolveBatteryCurrentMa
import com.c0d3h01.androidtweaker.domain.battery.resolveBatteryVoltageMv
import com.c0d3h01.androidtweaker.domain.battery.toEnergyCapacity
import com.c0d3h01.androidtweaker.domain.battery.toMahCapacity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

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

/** Normalises framework battery APIs plus readable sysfs into one [BatteryReading]. */
@Singleton
class BatteryReader @Inject constructor(@param:ApplicationContext private val context: Context) {
  private val sensors = BatterySensors()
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
    val frameworkCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
    val current = batteryCurrentMa(frameworkCurrent)?.takeIf { it != 0 } ?: resolveBatteryCurrentMa(
      frameworkNow = frameworkCurrent,
      sysfsNow = sensors.longs("current_now"),
      frameworkAverage = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
      allowZero = plugged != Plugged.NONE && status in setOf(BatteryStatus.IDLE, BatteryStatus.FULL),
    )
    val broadcastVoltage = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
    val voltage = broadcastVoltage?.takeIf { it > 1_000 } ?: resolveBatteryVoltageMv(broadcastVoltage, sensors.longs("voltage_now"))
    val temp = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
      ?.toLong()?.let(::batteryTempFromTenths)
      ?: sensors.longs("temp").firstNotNullOfOrNull(::batteryTempFromTenths)
    val counter = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 }?.toLong()
      ?: sensors.long("charge_counter")?.takeIf { it > 0 }
    val full = sensors.long("charge_full")?.toMahCapacity() ?: sensors.long("energy_full")?.toEnergyCapacity(voltage)
    return BatteryReading(
      at = System.currentTimeMillis(),
      level = level,
      status = status,
      plugged = plugged,
      currentMa = current,
      voltageMv = voltage,
      tempC = temp,
      chargeCounterUah = counter,
      designMah = designCapacity(),
      fullMah = full?.takeIf { it > 0 },
      cycles = sensors.long("cycle_count")?.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt()
        ?: sticky?.getIntExtra("android.os.extra.CYCLE_COUNT", -1)?.takeIf { it >= 0 },
      health = sensors.text("health"),
      screenOn = context.getSystemService(PowerManager::class.java)?.isInteractive ?: true,
    )
  }

  @Volatile private var design: Int? = null

  /** Design capacity from the kernel, the framework, or nothing. */
  fun designCapacity(): Int? {
    design?.let { return it }
    val found = sensors.long("charge_full_design")?.toMahCapacity()
      ?: sensors.long("energy_full_design")?.let { raw ->
        val mv = sensors.long("voltage_now")?.let { if (it > 10_000) it / 1000 else it }
        mv?.let { (raw / it).toInt().takeIf { mah -> mah in 1_000..20_000 } }
      }
      ?: runCatching {
        @Suppress("DiscouragedApi")
        val id = context.resources.getIdentifier("config_batteryCapacity", "integer", "android")
        if (id != 0) context.resources.getInteger(id).takeIf { it in 1_000..20_000 } else null
      }.getOrNull()
    design = found
    return found
  }

  companion object {
    fun deepSleepNow(): Long = (SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()).coerceAtLeast(0)
  }
}
