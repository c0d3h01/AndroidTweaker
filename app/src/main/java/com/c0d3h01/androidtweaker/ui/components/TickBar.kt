package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val TICKS = 50

/** The ticks between two shares of the scale. Equal shares light everything up to them. */
internal fun litTicks(from: Float, to: Float, count: Int = TICKS): IntRange {
  val end = (to.coerceIn(0f, 1f) * count).roundToInt()
  val start = (from.coerceIn(0f, 1f) * count).roundToInt()
  return (if (start < end) start else 0) until end
}

/**
 * The scale of a tuner dial: a level, or a range from [from] to [to], out of 1.
 * [marker] sets one bright tick. Always beside the number it shows, so screen readers skip it.
 */
@Composable
fun TickBar(
  to: Float?,
  modifier: Modifier = Modifier,
  from: Float = 0f,
  marker: Float? = null,
  color: Color = MaterialTheme.colorScheme.primary,
  height: Dp = 22.dp,
) {
  val off = MaterialTheme.colorScheme.surfaceContainerHighest
  val bright = MaterialTheme.colorScheme.onSurface
  Canvas(modifier.fillMaxWidth().height(height)) {
    val lit = if (to == null) IntRange.EMPTY else litTicks(from, to)
    val marked = marker?.let { (it.coerceIn(0f, 1f) * TICKS).roundToInt().coerceAtMost(TICKS - 1) }
    val step = size.width / TICKS
    val width = step - minOf(3.dp.toPx(), step * 0.4f)
    repeat(TICKS) { i ->
      val extra = if (i == marked) 4.dp.toPx() else 0f
      drawRoundRect(
        when (i) {
          marked -> bright
          in lit -> color
          else -> off
        },
        topLeft = Offset(i * step + (step - width) / 2, -extra), size = Size(width, size.height + 2 * extra), cornerRadius = CornerRadius(1.5.dp.toPx()),
      )
    }
  }
}
