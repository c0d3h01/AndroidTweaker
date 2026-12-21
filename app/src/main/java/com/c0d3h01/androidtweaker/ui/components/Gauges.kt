package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import kotlin.math.cos
import kotlin.math.sin

/**
 * The brand dial: a 270° arc with tick marks, a sprung needle-tip and an
 * optional breathing glow while [live] (e.g. charging).
 */
@Composable
fun DialGauge(
  fraction: Float?,
  color: Color,
  modifier: Modifier = Modifier,
  size: Dp = 220.dp,
  stroke: Dp = 14.dp,
  live: Boolean = false,
  content: @Composable BoxScope.() -> Unit,
) {
  val target = (fraction ?: 0f).coerceIn(0f, 1f)
  val sweep by animateFloatAsState(target, Motion.gauge(), label = "dial")
  val tint by animateColorAsState(color, Motion.effects(), label = "dialColor")
  val track = MaterialTheme.colorScheme.surfaceContainerHighest
  val tick = MaterialTheme.colorScheme.outlineVariant
  val pulse = rememberInfiniteTransition(label = "pulse")
  val breathing by pulse.animateFloat(0.15f, 0.45f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "glow")
  val glow = if (LocalReduceMotion.current) 0.3f else breathing
  Box(modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(Modifier.size(size)) {
      val strokePx = stroke.toPx()
      val inset = strokePx * 1.8f
      val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
      val topLeft = Offset(inset, inset)
      val start = 135f
      val total = 270f
      val radius = arcSize.width / 2
      val center = Offset(this.size.width / 2, this.size.height / 2)
      for (i in 0..27) {
        val angle = Math.toRadians((start + total * i / 27).toDouble())
        val outer = radius + strokePx * 1.4f
        val inner = outer - if (i % 9 == 0) strokePx * 0.9f else strokePx * 0.45f
        drawLine(
          tick,
          Offset(center.x + (cos(angle) * inner).toFloat(), center.y + (sin(angle) * inner).toFloat()),
          Offset(center.x + (cos(angle) * outer).toFloat(), center.y + (sin(angle) * outer).toFloat()),
          strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
        )
      }
      drawArc(track, start, total, false, topLeft, arcSize, style = Stroke(strokePx, cap = StrokeCap.Round))
      if (live) {
        drawArc(tint.copy(alpha = glow), start, total * sweep, false, topLeft, arcSize, style = Stroke(strokePx * 2.4f, cap = StrokeCap.Round))
      }
      if (fraction != null) {
        rotate(start, center) {
          drawArc(
            Brush.sweepGradient(0f to tint.copy(alpha = 0.55f), (total * sweep / 360f).coerceAtLeast(0.01f) to tint, center = center),
            0f, total * sweep, false, topLeft, arcSize, style = Stroke(strokePx, cap = StrokeCap.Round),
          )
        }
        val tip = Math.toRadians((start + total * sweep).toDouble())
        val tipCenter = Offset(center.x + (cos(tip) * radius).toFloat(), center.y + (sin(tip) * radius).toFloat())
        drawCircle(tint, strokePx * 0.85f, tipCenter)
        drawCircle(Color.White.copy(alpha = 0.9f), strokePx * 0.32f, tipCenter)
      }
    }
    content()
  }
}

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
