package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.flower.seed
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlin.math.PI

/** A switch: its seed rolls to the other side and flowers. The row around it says what it does. */
@Composable
internal fun SeedSwitch(on: Boolean, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val moved by animateFloatAsState(if (on) 1f else 0f, motionOrSnap(Motion.pop(460)), label = "switch")
  val path = remember { Path() }
  Canvas(modifier.size(44.dp, 26.dp)) {
    val share = moved.coerceIn(0f, 1f)
    drawRoundRect(lerp(paint.off, paint.solid, share), cornerRadius = CornerRadius(size.height / 2))
    seed(
      path, Offset((13 + 18 * moved).dp.toPx(), size.height / 2), 10.5.dp.toPx() * (0.72f + 0.3f * moved), share,
      (PI / 2).toFloat() * moved, lerp(paint.page, paint.heart, share),
    )
  }
}

/** The seed of a word that can be on or off. */
@Composable
internal fun SwitchSeed(on: Boolean) {
  val paint = LocalPaint.current
  val moved by animateFloatAsState(if (on) 1f else 0f, motionOrSnap(Motion.pop(460)), label = "switchSeed")
  val path = remember { Path() }
  Canvas(Modifier.size(13.dp)) {
    seed(path, center, 6.5.dp.toPx() * (0.6f + 0.55f * moved), moved.coerceIn(0f, 1f), (PI / 4).toFloat() * moved, lerp(paint.off, paint.heart, moved.coerceIn(0f, 1f)))
  }
}

/** A box to check, as a seed that opens. */
@Composable
internal fun SeedCheck(on: Boolean) {
  val paint = LocalPaint.current
  val moved by animateFloatAsState(if (on) 1f else 0f, motionOrSnap(Motion.pop()), label = "check")
  val path = remember { Path() }
  Canvas(Modifier.size(22.dp)) {
    val share = moved.coerceIn(0f, 1f)
    seed(path, center, 11.dp.toPx() * (0.8f + 0.35f * moved), share, 0f, lerp(paint.off, paint.mode.text, share))
    if (share > 0.4f) {
      val unit = 12.dp.toPx() / 24
      val from = center - Offset(12 * unit, 12 * unit)
      path.rewind()
      path.moveTo(from.x + 4 * unit, from.y + 12.5f * unit)
      path.lineTo(from.x + 9 * unit, from.y + 17.5f * unit)
      path.lineTo(from.x + 20 * unit, from.y + 6.5f * unit)
      drawPath(path, paint.onInk, alpha = (share - 0.4f) / 0.6f, style = Stroke(3.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
  }
}
