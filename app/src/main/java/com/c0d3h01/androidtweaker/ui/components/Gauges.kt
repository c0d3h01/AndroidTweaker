package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * Material 3 Expressive linear meter: a thick rounded active bar, a gap, the
 * remaining track, and a stop dot marking the end of the scale.
 */
@Composable
fun LinearMeter(fraction: Float?, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
  val value by animateFloatAsState((fraction ?: 0f).coerceIn(0f, 1f), Motion.gauge(), label = "meter")
  val tint by animateColorAsState(color, Motion.effects(), label = "meterColor")
  val track = MaterialTheme.colorScheme.surfaceContainerHighest
  Canvas(modifier.fillMaxWidth().height(height)) {
    val h = this.size.height
    val r = CornerRadius(h / 2)
    val gap = 4.dp.toPx()
    val active = this.size.width * value
    val trackStart = if (value > 0f) (active + gap).coerceAtMost(this.size.width) else 0f
    if (trackStart < this.size.width) {
      drawRoundRect(track, topLeft = Offset(trackStart, 0f), size = Size(this.size.width - trackStart, h), cornerRadius = r)
      drawCircle(tint, radius = h * 0.2f, center = Offset(this.size.width - h / 2, h / 2))
    }
    if (value > 0f) drawRoundRect(tint, size = Size(active.coerceAtLeast(h), h), cornerRadius = r)
  }
}
