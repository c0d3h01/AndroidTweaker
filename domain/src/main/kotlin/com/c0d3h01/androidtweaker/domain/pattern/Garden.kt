package com.c0d3h01.androidtweaker.domain.pattern

import kotlin.math.hypot

/** A circle of the garden, around ([x], [y]). */
data class Plot(var x: Double, var y: Double, val radius: Double)

/** Every circle, and how high the whole is. */
data class Garden(val plots: List<Plot>, val height: Double) {
  companion object {
    private const val TRIES = 16
    private const val STEPS = 420
    private const val GAP = 4

    /**
     * Packs circles of these [sizes] into [width], loosely like stones: all float up and push each
     * other aside. The flattest of a few tries wins. The same input always gives the same garden.
     */
    fun pack(sizes: List<Double>, width: Double): Garden = (0 until TRIES).map { attempt ->
      val random = Mulberry32(attempt * 97 + 5)
      val plots = sizes.mapIndexed { i, size -> Plot(size / 2 + random.next() * (width - size), i * 46 + size / 2, size / 2) }
      repeat(STEPS) { step ->
        plots.forEach { it.y -= 1.5 * (1 - step / 430.0) }
        repeat(3) {
          for (i in plots.indices) for (j in i + 1 until plots.size) pushApart(plots[i], plots[j])
          plots.forEach {
            it.x = minOf(width - it.radius, it.x).coerceAtLeast(it.radius)
            it.y = it.y.coerceAtLeast(it.radius)
          }
        }
      }
      settle(plots)
      Garden(plots, plots.maxOf { it.y + it.radius })
    }.minBy { it.height }

    /** On a narrow screen two circles can still overlap at the top. The later one then makes room downwards. */
    private fun settle(plots: List<Plot>): Unit = repeat(STEPS) {
      var clear = true
      for (i in plots.indices) for (j in i + 1 until plots.size) {
        val (upper, lower) = if (plots[i].y <= plots[j].y) plots[i] to plots[j] else plots[j] to plots[i]
        val over = upper.radius + lower.radius - hypot(lower.x - upper.x, lower.y - upper.y)
        if (over > 1.5) {
          lower.y += over / 2 + 1
          clear = false
        }
      }
      if (clear) return
    }

    private fun pushApart(a: Plot, b: Plot) {
      val dx = b.x - a.x
      val dy = b.y - a.y
      val near = a.radius + b.radius + GAP
      val distance = hypot(dx, dy).let { if (it == 0.0) 1.0 else it }
      if (distance >= near) return
      val share = (near - distance) / 2 / distance
      a.x -= dx * share
      a.y -= dy * share
      b.x += dx * share
      b.y += dy * share
    }
  }
}
