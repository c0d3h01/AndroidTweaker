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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * Compact ring in the Material 3 Expressive style: the active arc and the
 * remaining track are separate rounded strokes with a gap between them.
 */
@Composable
fun RingGauge(fraction: Float?, color: Color, modifier: Modifier = Modifier, size: Dp = 44.dp, stroke: Dp = 5.dp) {
  val value by animateFloatAsState((fraction ?: 0f).coerceIn(0f, 1f), Motion.gauge(), label = "ring")
  val tint by animateColorAsState(color, Motion.effects(), label = "ringColor")
  val track = MaterialTheme.colorScheme.surfaceContainerHighest
  Canvas(modifier.size(size)) {
    val s = stroke.toPx()
    val arc = Size(this.size.width - s, this.size.height - s)
    val topLeft = Offset(s / 2, s / 2)
    // Round caps extend each stroke, so the visible gap needs the cap width on top of the spacing.
    val gapDegrees = Math.toDegrees(((s + 4.dp.toPx()) / (arc.width / 2)).toDouble()).toFloat()
    val sweep = 360f * value
    when {
      value <= 0f -> drawArc(track, -90f, 360f, false, topLeft, arc, style = Stroke(s))
      value >= 1f -> drawArc(tint, -90f, 360f, false, topLeft, arc, style = Stroke(s))
      else -> {
        val trackSweep = 360f - sweep - gapDegrees * 2
        if (trackSweep > 0f) drawArc(track, -90f + sweep + gapDegrees, trackSweep, false, topLeft, arc, style = Stroke(s, cap = StrokeCap.Round))
        drawArc(tint, -90f, sweep, false, topLeft, arc, style = Stroke(s, cap = StrokeCap.Round))
      }
    }
  }
}

/**
 * Material 3 Expressive linear meter: a thick rounded active bar, a gap, the
 * remaining track, and a stop dot marking the end of the scale.
 */
@Composable
fun LinearMeter(fraction: Float?, color: Color, modifier: Modifier = Modifier, height: Dp = 10.dp) {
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
