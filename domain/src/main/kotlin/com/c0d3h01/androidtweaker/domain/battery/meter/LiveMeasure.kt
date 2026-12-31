package com.c0d3h01.androidtweaker.domain.battery.meter

import kotlinx.serialization.Serializable

/** Drain in percent per hour, measured for [ms]. [error] is its largest counting error, as a share of it. */
@Serializable
data class CountedDrain(val perHour: Float, val error: Float, val ms: Long)

/** What [BatteryMeter] worked out from the readings so far. */
@Serializable
data class LiveMeasure(
  /** Average over the last minute; positive charges the battery. */
  val averageMa: Int? = null,
  /** Drain right now from [averageMa], with the screen on and off the charger. */
  val nowPerHour: Float? = null,
  /** Drain from the charge counter, per screen state. */
  val screenOn: CountedDrain? = null,
  val screenOff: CountedDrain? = null,
  /** What the battery holds when full, from the charge that is in it now. */
  val capacityMah: Int? = null,
  /** True when [capacityMah] is exact enough to judge the battery's health. */
  val capacityForHealth: Boolean = false,
)
