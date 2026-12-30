package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.c0d3h01.androidtweaker.ui.theme.LocalModeFill
import com.c0d3h01.androidtweaker.ui.theme.LocalSeeds
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One seed of an icon on a grid of 30 by 30. A [heart] turns yellow when the icon is selected. */
class Seed(val x: Float, val y: Float, val radius: Float, val heart: Boolean = false)

/** Icons made of the same seeds as the flower. */
object SeedIcons {
  val flower = List(14) { i ->
    val r = 3.45f * sqrt(i + 0.4f)
    Seed(15 + r * cos(i * 2.39996f), 15 + r * sin(i * 2.39996f), 1.75f + i * 0.045f, heart = i < 3)
  }
  val sliders = listOf(1, 3, 2).flatMapIndexed { row, knob -> List(5) { Seed(3f + it * 6, 6f + row * 9, if (it == knob) 3.5f else 1.7f, heart = it == knob) } }
  val level = List(16) { Seed(6f + it % 4 * 6, 24f - it / 4 * 6, if (it < 12) 2.5f else 1.3f, heart = it < 4) }
  val ring = listOf(Seed(15f, 15f, 3.4f, heart = true)) + List(9) { Seed(15 + 10.5f * cos(it * 0.698f), 15 + 10.5f * sin(it * 0.698f), 2.5f) }
}

/** An icon whose seeds grow one after another when it becomes [selected]. */
@Composable
fun SeedIcon(seeds: List<Seed>, selected: Boolean, size: Dp = 30.dp) {
  val grown by animateFloatAsState(if (selected) 1f else 0f, motionOrSnap(spring(dampingRatio = 0.7f, stiffness = 260f)), label = "seedIcon")
  val rest = MaterialTheme.colorScheme.outline
  val color by animateColorAsState(if (selected) LocalModeFill.current else rest, Motion.effects(), label = "seedColor")
  val heart by animateColorAsState(if (selected) LocalSeeds.current.heart else rest, Motion.effects(), label = "seedHeart")
  Canvas(Modifier.size(size)) {
    val unit = this.size.minDimension / 30
    seeds.forEachIndexed { i, seed ->
      val late = i * 0.03f
      val share = ((grown - late) / (1 - late)).coerceAtLeast(0f)
      drawCircle(if (seed.heart) heart else color, seed.radius * unit * 1.12f * (0.72f + 0.4f * share), Offset(seed.x * unit, seed.y * unit))
    }
  }
}
