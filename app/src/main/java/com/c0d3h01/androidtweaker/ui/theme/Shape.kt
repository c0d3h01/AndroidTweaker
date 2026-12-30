package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A petal: two soft corners and two tight ones. Everything that can be pressed has it; round things only show data. */
fun petal(soft: Dp, tight: Dp) = RoundedCornerShape(topStart = soft, topEnd = tight, bottomEnd = soft, bottomStart = tight)

/**
 * Traces a flower with [lobes] around [center]: the radius waves by [depth] of itself, and [turn]
 * (radians) rotates it. Two points for each step of a lobe make the wave smooth enough.
 */
fun Path.flower(center: Offset, radius: Float, lobes: Int, depth: Float, turn: Float = 0f) {
  val steps = lobes * 12
  repeat(steps) { i ->
    val angle = 2 * PI.toFloat() * i / steps
    val r = radius * (1 - depth + depth * cos(lobes * angle))
    val x = center.x + r * cos(angle + turn)
    val y = center.y + r * sin(angle + turn)
    if (i == 0) moveTo(x, y) else lineTo(x, y)
  }
  close()
}

/** The eight petals of a switch that is on, and of a checked box. */
val FlowerShape: Shape = GenericShape { size: Size, _ -> flower(Offset(size.width / 2, size.height / 2), size.minDimension / 2, 8, 0.135f) }
