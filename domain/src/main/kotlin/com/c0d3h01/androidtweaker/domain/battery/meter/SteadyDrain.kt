package com.c0d3h01.androidtweaker.domain.battery.meter

/**
 * Evens out the drain of the last minute over ten minutes. Without a history the time left comes
 * from it, and opening one page must not take hours off what the page before it said.
 */
class SteadyDrain {
  private var mean: Float? = null
  private var seenMs = 0L
  private var lastMs = 0L

  /** Adds the drain at [atMs]. Null where it can't be told now, which keeps what is known. */
  @Synchronized
  fun add(atMs: Long, perHour: Float?, plugged: Boolean): Float? {
    if (plugged || atMs - lastMs > FORGET_MS) {
      mean = null
      seenMs = 0
    }
    if (perHour == null || plugged) return mean
    // One reading after a pause says no more than one in a row of them.
    val step = (atMs - lastMs).coerceIn(1, STEP_MS)
    lastMs = atMs
    seenMs = (seenMs + step).coerceAtMost(WINDOW_MS)
    val before = mean ?: perHour
    return (before + (perHour - before) * step / seenMs).also { mean = it }
  }

  private companion object {
    const val WINDOW_MS = 10 * 60_000L
    const val STEP_MS = 5_000L
    const val FORGET_MS = 30 * 60_000L
  }
}
