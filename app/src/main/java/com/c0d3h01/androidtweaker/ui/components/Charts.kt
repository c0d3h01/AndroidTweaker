package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Readout

data class ChartPoint(val x: Float, val y: Float)

/**
 * Smooth area chart with a draw-in animation and press-and-drag scrubbing.
 * [label] formats the scrubbed point for the floating readout.
 */
@Composable
fun AreaChart(
  points: List<ChartPoint>,
  color: Color,
  modifier: Modifier = Modifier,
  height: Dp = 160.dp,
  minY: Float? = null,
  maxY: Float? = null,
  label: ((ChartPoint) -> String)? = null,
) {
  if (points.size < 2) return
  val reveal = remember { Animatable(0f) }
  LaunchedEffect(Unit) { reveal.animateTo(1f, Motion.gauge()) }
  var size by remember { mutableStateOf(IntSize.Zero) }
  var scrub by remember { mutableStateOf<Int?>(null) }
  val haptic = rememberHaptic()
  val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
  val xs = points.map { it.x }
  val ys = points.map { it.y }
  val x0 = xs.min()
  val x1 = xs.max().takeIf { it > x0 } ?: (x0 + 1f)
  val y0 = minY ?: ys.min()
  val y1 = (maxY ?: ys.max()).takeIf { it > y0 } ?: (y0 + 1f)

  fun nearest(px: Float): Int {
    val x = x0 + (px / size.width.coerceAtLeast(1)) * (x1 - x0)
    return points.indices.minBy { kotlin.math.abs(points[it].x - x) }
  }

  Box(
    modifier.fillMaxWidth().height(height)
      .onSizeChanged { size = it }
      .pointerInput(points) {
        detectTapGestures(
          onPress = { offset ->
            scrub = nearest(offset.x)
            haptic(HapticFeedbackType.TextHandleMove)
            tryAwaitRelease()
            scrub = null
          },
        )
      }
      .pointerInput(points) {
        detectDragGestures(
          onDragStart = { scrub = nearest(it.x) },
          onDragEnd = { scrub = null },
          onDragCancel = { scrub = null },
        ) { change, _ ->
          val next = nearest(change.position.x)
          if (next != scrub) haptic(HapticFeedbackType.TextHandleMove)
          scrub = next
        }
      },
  ) {
    Canvas(Modifier.fillMaxWidth().height(height)) {
      val w = this.size.width
      val h = this.size.height
      fun at(p: ChartPoint) = Offset((p.x - x0) / (x1 - x0) * w, h - (p.y - y0) / (y1 - y0) * h * 0.92f - h * 0.04f)
      for (i in 1..3) drawLine(grid, Offset(0f, h * i / 4), Offset(w, h * i / 4), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
      val visible = (points.size * reveal.value).toInt().coerceIn(2, points.size)
      val line = Path()
      points.take(visible).forEachIndexed { i, p ->
        val o = at(p)
        if (i == 0) line.moveTo(o.x, o.y) else {
          val prev = at(points[i - 1])
          val mid = (prev.x + o.x) / 2
          line.cubicTo(mid, prev.y, mid, o.y, o.x, o.y)
        }
      }
      val area = Path().apply {
        addPath(line)
        lineTo(at(points[visible - 1]).x, h)
        lineTo(at(points[0]).x, h)
        close()
      }
      drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f))))
      drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
      scrub?.let { index ->
        val o = at(points[index])
        drawLine(color.copy(alpha = 0.5f), Offset(o.x, 0f), Offset(o.x, h), 1.5.dp.toPx())
        drawCircle(color, 6.dp.toPx(), o)
        drawCircle(Color.White, 2.5.dp.toPx(), o)
      }
    }
    val index = scrub
    if (index != null && label != null) {
      val xFraction = (points[index].x - x0) / (x1 - x0)
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.inverseSurface,
        modifier = Modifier.align(if (xFraction > 0.6f) Alignment.TopStart else Alignment.TopEnd).padding(4.dp),
      ) {
        Text(label(points[index]), style = Readout.small, color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
      }
    }
  }
}

/** Tiny trend line for tiles; no interaction. */
@Composable
fun Sparkline(values: List<Float>, color: Color, modifier: Modifier = Modifier, height: Dp = 36.dp) {
  if (values.size < 2) return
  Canvas(modifier.fillMaxWidth().height(height)) {
    val lo = values.min()
    val hi = values.max().takeIf { it > lo } ?: (lo + 1f)
    val step = this.size.width / (values.size - 1)
    val path = Path()
    values.forEachIndexed { i, v ->
      val o = Offset(i * step, this.size.height - (v - lo) / (hi - lo) * this.size.height)
      if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
    }
    val fill = Path().apply {
      addPath(path)
      lineTo(this@Canvas.size.width, this@Canvas.size.height)
      lineTo(0f, this@Canvas.size.height)
      close()
    }
    drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.25f), Color.Transparent)))
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
  }
}

/** Proportional horizontal bar of segments (e.g. screen on / awake / deep sleep). */
@Composable
fun SegmentBar(segments: List<Pair<Float, Color>>, modifier: Modifier = Modifier, height: Dp = 14.dp) {
  val total = segments.sumOf { it.first.toDouble() }.toFloat().takeIf { it > 0f } ?: return
  val reveal = remember { Animatable(0f) }
  LaunchedEffect(Unit) { reveal.animateTo(1f, Motion.gauge()) }
  Canvas(modifier.fillMaxWidth().height(height)) {
    var x = 0f
    val gap = 3.dp.toPx()
    segments.filter { it.first > 0f }.forEach { (value, color) ->
      val w = (this.size.width * value / total * reveal.value - gap).coerceAtLeast(0f)
      drawRoundRect(color, Offset(x, 0f), androidx.compose.ui.geometry.Size(w, this.size.height), androidx.compose.ui.geometry.CornerRadius(this.size.height / 2))
      x += w + gap
    }
  }
}
