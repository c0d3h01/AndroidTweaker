package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Work of unknown length: eight seeds that take turns at being the largest. */
@Composable
fun Spinner(modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.text, size: Dp = 22.dp) {
  val step = if (LocalReduceMotion.current) null else rememberInfiniteTransition(label = "spinner").animateFloat(
    0f, 8f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spinnerStep",
  )
  Canvas(modifier.size(size)) {
    val unit = this.size.minDimension / 22
    val first = step?.value?.toInt() ?: 0
    repeat(8) { i ->
      val angle = i * (PI / 4).toFloat()
      val age = (first - i + 8) % 8
      drawCircle(color, (2.4f - age * 1.3f / 7) * unit, center + Offset(8.4f * unit * cos(angle), 8.4f * unit * sin(angle)))
    }
  }
}
