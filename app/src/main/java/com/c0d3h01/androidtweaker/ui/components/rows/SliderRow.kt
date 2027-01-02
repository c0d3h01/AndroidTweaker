package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.faded
import com.c0d3h01.androidtweaker.ui.components.flower.seed
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlin.math.roundToInt

private val SLIDER_PITCH = 12.dp

/**
 * A whole number to slide. It ticks at each [step] and calls [onCommit] once, when the finger leaves,
 * so that nothing is stored on every frame. Without [words] the row above it says what it is.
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
  words: Boolean = true,
  onMove: (Int) -> Unit = {},
  format: (Int) -> String = { it.toString() },
) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val commit by rememberUpdatedState(onCommit)
  val moved by rememberUpdatedState(onMove)
  var held by remember { mutableStateOf<Int?>(null) }
  // The new value arrives a moment after the finger left. Until then the thumb stays where it was put.
  val shown = held ?: value
  val span = (range.last - range.first).coerceAtLeast(1)
  val place by animateFloatAsState((shown - range.first).toFloat() / span, motionOrSnap(Motion.settle(900f)), label = "slider")
  val path = remember { Path() }
  LaunchedEffect(value) { held = null }
  Column(modifier.fillMaxWidth().padding(top = 2.dp).alpha(faded(enabled))) {
    if (words) Row {
      Text(title, Modifier.weight(1f), style = Type.value, color = paint.ink2)
      Text(format(shown), style = Type.value.copy(fontWeight = Type.strong.fontWeight), color = paint.ink)
    }
    Canvas(
      Modifier.fillMaxWidth().height(36.dp)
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
            if (next != held) {
              haptic(HapticFeedbackType.SegmentFrequentTick)
              moved(next)
            }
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
      val count = (size.width / SLIDER_PITCH.toPx()).roundToInt()
      val pitch = size.width / count
      repeat(count) { i ->
        val x = (i + 0.5f) * pitch
        drawCircle(if (x < thumb) paint.mode.fill else paint.off, 4.5.dp.toPx(), Offset(x, size.height / 2))
      }
      seed(path, Offset(thumb, size.height / 2), edge, 1f, place * 4f, paint.ink)
    }
  }
}
