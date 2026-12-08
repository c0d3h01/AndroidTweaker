package com.c0d3h01.androidtweaker.domain.battery

import kotlin.math.abs
import kotlin.math.roundToInt

/** Framework current is microamps; [Int.MIN_VALUE] means "unsupported". */
fun batteryCurrentMa(microamps: Int?): Int? =
  microamps?.takeUnless { it == Int.MIN_VALUE }?.let { (it / 1000.0).roundToInt() }

/** All sources use microamps; zero instantaneous values must not hide a usable fallback. */
fun resolveBatteryCurrentMa(
  frameworkNow: Int?,
  sysfsNow: List<Long>,
  frameworkAverage: Int?,
  allowZero: Boolean,
): Int? {
  val candidates = listOfNotNull(batteryCurrentMa(frameworkNow)) +
    sysfsNow.filter { it in -100_000_000L..100_000_000L }.map { (it / 1000.0).roundToInt() } +
    listOfNotNull(batteryCurrentMa(frameworkAverage))
  return candidates.firstOrNull { it != 0 } ?: if (allowZero) candidates.firstOrNull() else null
}

fun batteryPowerWatts(currentMa: Int?, voltageMv: Int?): Float? {
  val current = currentMa ?: return null
  val voltage = voltageMv?.takeIf { it > 0 } ?: return null
  return abs(current.toDouble()).times(voltage).div(1_000_000).toFloat()
}

/** Broadcast voltage is mV; kernel voltage_now uses microvolts. */
fun resolveBatteryVoltageMv(broadcastMv: Int?, sysfsMicrovolts: List<Long>): Int? =
  broadcastMv?.takeIf { it > 1_000 }
    ?: sysfsMicrovolts.asSequence().map { it / 1000 }.firstOrNull { it in 1_001..100_000 }?.toInt()

/**
 * Converts a raw thermal reading to Celsius. Kernels report millidegrees most of
 * the time, but a few legacy drivers report deci-degrees or degrees.
 */
fun normalizeTempC(raw: Long): Float? {
  val c = when {
    raw > 200_000 -> return null
    raw >= 1_000 -> raw / 1000f
    raw >= 200 -> raw / 10f
    raw >= 20 -> raw.toFloat()
    else -> return null
  }
  return c.takeIf { it in -20f..150f }
}

/** Kernel counters come as mAh or µAh depending on the driver. */
fun Long.toMahCapacity(): Int? =
  when {
    this <= 0 -> null
    this <= 20_000 -> toInt()
    else -> (this / 1000).toInt()
  }?.takeIf { it in 1_000..20_000 }

/** `energy_full*` is µWh (mWh or Wh on a few drivers); µWh / mV = mAh. */
fun Long.toEnergyCapacity(voltageMv: Int?): Int? {
  if (this <= 0) return null
  val mv = voltageMv ?: 3_800
  val uwh = when {
    this < 1_000 -> this * 1_000_000
    this < 1_000_000 -> this * 1_000
    else -> this
  }
  return (uwh / mv).toInt().takeIf { it in 1_000..20_000 }
}

/** Both EXTRA_TEMPERATURE and Linux power_supply/temp use tenths of a degree Celsius. */
fun batteryTempFromTenths(raw: Long): Float? = raw.takeIf { it in -500L..1_500L }?.let { it / 10f }
