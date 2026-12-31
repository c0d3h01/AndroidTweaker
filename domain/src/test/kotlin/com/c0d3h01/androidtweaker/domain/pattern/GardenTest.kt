package com.c0d3h01.androidtweaker.domain.pattern

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GardenTest {
  private val sizes = listOf(160.0, 160.0, 132.0, 132.0, 132.0, 120.0, 132.0, 132.0, 120.0, 120.0, 132.0, 132.0)

  @Test fun nothingTouchesOrLeavesTheGarden() {
    for (width in listOf(292.0, 332.0, 372.0, 383.0, 612.0)) for (scale in listOf(1.0, 1.3)) {
      val garden = Garden.pack(sizes.map { it * scale }, width)
      garden.plots.forEachIndexed { i, a ->
        assertTrue(a.x - a.radius >= -0.01 && a.x + a.radius <= width + 0.01 && a.y - a.radius >= -0.01)
        garden.plots.drop(i + 1).forEach { b -> assertTrue(hypot(a.x - b.x, a.y - b.y) >= a.radius + b.radius + 4.9) }
      }
    }
  }

  @Test fun theSameInputGivesTheSameGarden() = assertEquals(Garden.pack(sizes, 383.0), Garden.pack(sizes, 383.0))
}
