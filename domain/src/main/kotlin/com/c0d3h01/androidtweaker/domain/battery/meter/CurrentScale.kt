package com.c0d3h01.androidtweaker.domain.battery.meter

import kotlin.math.abs

/** As microamps this is under 20 mA, as milliamps over 20 A: only the first can happen. */
private const val SURELY_MICROAMPS = 20_000L

/** As milliamps, more than a phone draws or charges with. */
private const val MOST_MILLIAMPS = 10_000L

/** Anything above this is a driver error. */
private const val MOST_MICROAMPS = 100_000_000L

/**
 * Android documents battery current in microamps, but some phones report milliamps.
 * One source keeps its unit, so this learns it from readings that only fit one of them:
 * a phone that is certainly busy never moves less than 10 mA.
 */
class CurrentScale {
  private var micro = false
  private var milli = false

  /** Goes up when earlier values turn out to have had the wrong unit. */
  var corrections = 0
    private set

  /** [busy] is true while the current can't really be close to zero. */
  fun toMa(raw: Long?, busy: Boolean): Double? {
    val size = abs(raw?.takeIf { it in -MOST_MICROAMPS..MOST_MICROAMPS } ?: return null)
    if (size >= SURELY_MICROAMPS) {
      if (milli) corrections++
      micro = true
      milli = false
    } else if (!micro && !milli && busy && size in 1 until MOST_MILLIAMPS) {
      milli = true
    }
    return if (milli) raw.toDouble() else raw / 1000.0
  }
}
