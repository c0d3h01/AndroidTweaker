package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.flower
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** A seed that [opening] turns from a dot (0) into a flower of eight petals (1). */
internal fun DrawScope.seed(path: Path, center: Offset, radius: Float, opening: Float, turn: Float, color: Color) {
  if (opening <= 0.01f) return drawCircle(color, radius, center)
  path.rewind()
  path.flower(center, radius, 8, 0.135f * opening.coerceIn(0f, 1.3f), turn)
  drawPath(path, color)
}

/** A switch: its seed rolls to the other side and flowers. The row around it says what it does. */
@Composable
internal fun SeedSwitch(on: Boolean, modifier: Modifier = Modifier) {
  val paint = LocalPaint.current
  val moved by animateFloatAsState(if (on) 1f else 0f, motionOrSnap(Motion.pop(460)), label = "switch")
  val path = remember { Path() }
  Canvas(modifier.size(54.dp, 32.dp)) {
    val share = moved.coerceIn(0f, 1f)
    drawRoundRect(lerp(paint.off, paint.solid, share), cornerRadius = CornerRadius(size.height / 2))
    seed(
      path, Offset((16 + 22 * moved).dp.toPx(), size.height / 2), 13.dp.toPx() * (0.72f + 0.3f * moved), share,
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
  Canvas(Modifier.size(16.dp)) {
    seed(path, center, 8.dp.toPx() * (0.6f + 0.55f * moved), moved.coerceIn(0f, 1f), (PI / 4).toFloat() * moved, lerp(paint.off, paint.heart, moved.coerceIn(0f, 1f)))
  }
}

/** A box to check, as a seed that opens. */
@Composable
internal fun SeedCheck(on: Boolean) {
  val paint = LocalPaint.current
  val moved by animateFloatAsState(if (on) 1f else 0f, motionOrSnap(Motion.pop()), label = "check")
  val path = remember { Path() }
  Canvas(Modifier.size(26.dp)) {
    val share = moved.coerceIn(0f, 1f)
    seed(path, center, 13.dp.toPx() * (0.8f + 0.35f * moved), share, 0f, lerp(paint.off, paint.mode.text, share))
    if (share > 0.4f) {
      val unit = 14.dp.toPx() / 24
      val from = center - Offset(12 * unit, 12 * unit)
      path.rewind()
      path.moveTo(from.x + 4 * unit, from.y + 12.5f * unit)
      path.lineTo(from.x + 9 * unit, from.y + 17.5f * unit)
      path.lineTo(from.x + 20 * unit, from.y + 6.5f * unit)
      drawPath(path, paint.onInk, alpha = (share - 0.4f) / 0.6f, style = Stroke(3.4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
  }
}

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

private val PITCH = 12.dp

/** A share of 1 as a line of dots; null while it is unknown. The number stands beside it, so screen readers skip it. */
@Composable
fun DotMeter(share: Float?, modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.fill, from: Float = 0f) {
  val off = LocalPaint.current.off
  val end by animateFloatAsState((share ?: 0f).coerceIn(0f, 1f), motionOrSnap(Motion.settle(60f)), label = "meter")
  Canvas(modifier.fillMaxWidth().height(12.dp)) {
    val count = (size.width / PITCH.toPx()).toInt().coerceAtLeast(1)
    val pitch = size.width / count
    repeat(count) { i ->
      val lit = if (share == null) 0f else ((end - i.toFloat() / count) * count).coerceIn(0f, 1f) * if ((i + 0.5f) / count < from) 0f else 1f
      drawCircle(lerp(off, color, lit), (2.5f + 2.5f * lit).dp.toPx(), Offset((i + 0.5f) * pitch, size.height / 2))
    }
  }
}

/**
 * A whole number to slide. It ticks at each [step] and calls [onCommit] once, when the finger leaves,
 * so that nothing is stored on every frame.
 */
@Composable
fun SliderRow(
  title: String,
  value: Int,
  range: IntRange,
  onCommit: (Int) -> Unit,
  modifier: Modifier = Modifier,
  step: Int = 1,
  enabled: Boolean = true,
  format: (Int) -> String = { it.toString() },
) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val commit by rememberUpdatedState(onCommit)
  var held by remember { mutableStateOf<Int?>(null) }
  // The new value arrives a moment after the finger left. Until then the thumb stays where it was put.
  val shown = held ?: value
  val span = (range.last - range.first).coerceAtLeast(1)
  val place by animateFloatAsState((shown - range.first).toFloat() / span, motionOrSnap(Motion.settle(900f)), label = "slider")
  val path = remember { Path() }
  LaunchedEffect(value) { held = null }
  Column(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 13.dp).alpha(if (enabled) 1f else 0.42f)) {
    Row {
      Text(title, Modifier.weight(1f), style = Type.value, color = paint.ink2)
      Text(format(shown), style = Type.value.copy(fontWeight = Type.strong.fontWeight), color = paint.ink)
    }
    Canvas(
      Modifier.fillMaxWidth().height(44.dp)
        .semantics(mergeDescendants = true) {
          contentDescription = title
          stateDescription = format(shown)
          progressBarRangeInfo = ProgressBarRangeInfo(shown.toFloat(), range.first.toFloat()..range.last.toFloat(), (span / step - 1).coerceAtLeast(0))
          if (!enabled) disabled()
          setProgress { target ->
            val next = ((target - range.first) / step).roundToInt() * step + range.first
            enabled && next in range && next != value && true.also { commit(next) }
          }
        }
        .pointerInput(range, step, enabled) {
          if (!enabled) return@pointerInput
          fun at(x: Float): Int {
            val edge = 15.dp.toPx()
            val share = ((x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f)
            return ((share * span / step).roundToInt() * step + range.first).coerceIn(range)
          }
          fun move(x: Float) {
            val next = at(x)
            if (next != held) haptic(HapticFeedbackType.SegmentFrequentTick)
            held = next
          }
          awaitEachGesture {
            val down = awaitFirstDown()
            // Only a sideways move holds the thumb: the page must still scroll when it starts here.
            val slid = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (slid != null) {
              move(slid.position.x)
              horizontalDrag(slid.id) { move(it.position.x); it.consume() }
              held?.let(commit)
            } else if (currentEvent.changes.none { it.pressed || it.isConsumed }) {
              move(down.position.x)
              held?.let(commit)
            }
          }
        },
    ) {
      val edge = 15.dp.toPx()
      val thumb = edge + (size.width - 2 * edge) * place
      val count = (size.width / PITCH.toPx()).toInt()
      val pitch = size.width / count
      repeat(count) { i ->
        val x = (i + 0.5f) * pitch
        drawCircle(if (x < thumb) paint.mode.fill else paint.off, 4.5.dp.toPx(), Offset(x, size.height / 2))
      }
      seed(path, Offset(thumb, size.height / 2), edge, 1f, place * 4f, paint.ink)
    }
  }
}
