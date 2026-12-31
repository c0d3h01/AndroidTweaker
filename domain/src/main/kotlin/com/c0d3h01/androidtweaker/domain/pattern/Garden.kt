package com.c0d3h01.androidtweaker.domain.pattern

import com.c0d3h01.androidtweaker.domain.measure.asked
import kotlinx.serialization.Serializable

/** A circle of the garden, around ([x], [y]). */
@Serializable
data class Plot(val x: Double, val y: Double, val radius: Double)

@Serializable
private data class Bed(val sizes: List<Double>, val width: Double)

/** Every circle, and how high the whole is. */
@Serializable
data class Garden(val plots: List<Plot>, val height: Double) {
  companion object {
    /** Packs circles of these [sizes] into [width], loosely like stones. The same input always gives the same garden. */
    fun pack(sizes: List<Double>, width: Double): Garden = Bed(sizes, width).asked("garden")
  }
}
