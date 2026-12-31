package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.core.engine.EngineActivity
import com.c0d3h01.androidtweaker.domain.engine.EngineCommand
import com.c0d3h01.androidtweaker.domain.engine.EngineResult
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import kotlinx.coroutines.delay

/** True for a moment after a [command] that started on this screen ended well. */
@Composable
fun EngineActivity.justDone(command: EngineCommand): Boolean {
  val running = running == command
  var before by remember { mutableStateOf<EngineResult?>(null) }
  var started by remember { mutableStateOf(false) }
  var done by remember { mutableStateOf(false) }
  LaunchedEffect(running) {
    if (running) {
      started = true
      before = lastResult
      done = false
    } else if (started) {
      started = false
      // A refused command leaves the result of the one before it.
      done = lastCommand == command && lastResult !== before && lastResult?.ok == true
      delay(1_300)
      done = false
    }
  }
  return done
}

/** A check mark that draws itself. */
@Composable
internal fun DrawnCheck(modifier: Modifier = Modifier, color: Color = LocalPaint.current.mode.text, size: Dp = 22.dp) {
  val drawn = remember { Animatable(0f) }
  val spec = motionOrSnap<Float>(Motion.fade(350))
  LaunchedEffect(Unit) { drawn.animateTo(1f, spec) }
  val path = remember { Path() }
  Canvas(modifier.size(size)) {
    val unit = this.size.minDimension / 24
    path.rewind()
    path.moveTo(4 * unit, 12.5f * unit)
    path.lineTo(9 * unit, 17.5f * unit)
    path.lineTo(20 * unit, 6.5f * unit)
    val length = 26 * unit
    if (drawn.value > 0) {
      drawPath(path, color, style = Stroke(2 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(length, length), length * (1 - drawn.value))))
    }
  }
}
