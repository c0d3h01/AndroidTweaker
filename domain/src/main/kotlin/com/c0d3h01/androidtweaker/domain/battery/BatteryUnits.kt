package com.c0d3h01.androidtweaker.domain.battery

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

// The work is done in Rust, in `measure/src/units.rs`.

@Serializable
private data class Voltage(val told: Int?, val sysfs: List<Long>)

@Serializable
private data class Energy(val raw: Long, val voltageMv: Int?)

fun batteryPowerWatts(currentMa: Int?, voltageMv: Int?): Float? = listOf(currentMa, voltageMv).asked("power")

/** Broadcast voltage is mV; kernel voltage_now uses microvolts. */
fun resolveBatteryVoltageMv(broadcastMv: Int?, sysfsMicrovolts: List<Long>): Int? = Voltage(broadcastMv, sysfsMicrovolts).asked("voltage")

/** Raw kernel temperature to Celsius, whether it is in millidegrees, tenths or degrees. */
fun normalizeTempC(raw: Long): Float? = raw.asked("celsius")

/** Kernel counters come as mAh or µAh depending on the driver. */
fun Long.toMahCapacity(): Int? = asked("chargeMah")

/** `energy_full*` is µWh (mWh or Wh on a few drivers); µWh / mV = mAh. */
fun Long.toEnergyCapacity(voltageMv: Int?): Int? = Energy(this, voltageMv).asked("energyMah")

/** Both EXTRA_TEMPERATURE and Linux power_supply/temp use tenths of a degree Celsius. */
fun batteryTempFromTenths(raw: Long): Float? = raw.asked("batteryCelsius")
