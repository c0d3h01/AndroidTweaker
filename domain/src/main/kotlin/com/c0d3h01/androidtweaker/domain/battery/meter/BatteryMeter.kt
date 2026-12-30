package com.c0d3h01.androidtweaker.domain.battery.meter

import com.c0d3h01.androidtweaker.domain.battery.BatteryStatus
import com.c0d3h01.androidtweaker.domain.battery.Plugged
import com.c0d3h01.androidtweaker.domain.measure.Native

/** Raw battery values exactly as Android or the kernel gave them; null is "not supported". */
data class RawBattery(
  /** A clock that also counts sleep. */
  val elapsedMs: Long,
  val level: Int?,
  val status: BatteryStatus,
  val plugged: Plugged,
  val screenOn: Boolean,
  val currentNow: Long? = null,
  val currentSysfs: List<Long> = emptyList(),
  val currentAverage: Long? = null,
  val counter: Long? = null,
  val designMah: Int? = null,
  val fullMah: Int? = null,
)

data class Metered(val currentMa: Int?, val chargeCounterUah: Long?, val live: LiveMeasure)

/**
 * Turns the battery values any app may read into comparable ones, and learns this phone's
 * units while doing so. The work is done in Rust, in `measure/src/meter.rs`.
 */
class BatteryMeter {
  private val meter = Native.newMeter()
  private val results = DoubleArray(12)

  @Synchronized
  fun add(raw: RawBattery): Metered {
    Native.addReading(
      meter, raw.elapsedMs, raw.level ?: Int.MIN_VALUE,
      charging = raw.status == BatteryStatus.CHARGING, plugged = raw.plugged != Plugged.NONE, screenOn = raw.screenOn,
      currentNow = raw.currentNow ?: Long.MIN_VALUE, currentAverage = raw.currentAverage ?: Long.MIN_VALUE,
      counter = raw.counter ?: Long.MIN_VALUE, designMah = raw.designMah ?: Int.MIN_VALUE, fullMah = raw.fullMah ?: Int.MIN_VALUE,
      currentSysfs = raw.currentSysfs.toLongArray(), results = results,
    )
    return Metered(
      currentMa = result(0)?.toInt(),
      chargeCounterUah = result(1)?.toLong(),
      live = LiveMeasure(
        averageMa = result(2)?.toInt(),
        nowPerHour = result(3)?.toFloat(),
        screenOn = counted(4),
        screenOff = counted(7),
        capacityMah = result(10)?.toInt(),
        capacityForHealth = results[11] != 0.0,
      ),
    )
  }

  private fun result(index: Int): Double? = results[index].takeUnless(Double::isNaN)

  private fun counted(index: Int): CountedDrain? =
    result(index)?.let { CountedDrain(it.toFloat(), results[index + 1].toFloat(), results[index + 2].toLong()) }

  /** Widgets make a meter of their own for each update, so its memory has to go with it. */
  protected fun finalize() = Native.freeMeter(meter)
}
