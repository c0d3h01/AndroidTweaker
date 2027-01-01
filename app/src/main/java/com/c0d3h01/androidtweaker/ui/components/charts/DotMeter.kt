package com.c0d3h01.androidtweaker.ui.components.charts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlin.math.roundToInt

internal val PITCH = 10.dp

/** A share of 1 as a line of dots; null while it is unknown. The number stands beside it, so screen readers skip it. */
@Composable
fun DotMeter(share: Float?, modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.fill, from: Float = 0f) {
  val off = LocalPaint.current.off
  val end by animateFloatAsState((share ?: 0f).coerceIn(0f, 1f), motionOrSnap(Motion.settle(60f)), label = "meter")
  Canvas(modifier.fillMaxWidth().height(10.dp)) {
    val count = (size.width / PITCH.toPx()).roundToInt().coerceAtLeast(1)
    val pitch = size.width / count
    repeat(count) { i ->
      val lit = if (share == null) 0f else ((end - i.toFloat() / count) * count).coerceIn(0f, 1f) * if ((i + 0.5f) / count < from) 0f else 1f
      drawCircle(lerp(off, color, lit), (2.5f + 1.7f * lit).dp.toPx(), Offset((i + 0.5f) * pitch, size.height / 2))
    }
  }
}
