package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.max

/** Lets a new look open as a flower from the spot that was touched, over a picture of the old one. */
internal class Reveal(private val layer: GraphicsLayer) {
  var touch = Offset.Unspecified
  var taking by mutableStateOf(false)
  var old by mutableStateOf<ImageBitmap?>(null)
  val open = Animatable(0f)
  val path = Path()

  suspend fun run(change: () -> Unit) {
    if (touch == Offset.Unspecified) return change()
    try {
      taking = true
      // The picture is taken while the next frame is drawn.
      repeat(2) { withFrameNanos {} }
      val picture = if (layer.size.width > 0 && layer.size.height > 0) layer.toImageBitmap() else null
      taking = false
      open.snapTo(0f)
      old = picture
      change()
      if (picture != null) open.animateTo(1f, tween(700, easing = CubicBezierEasing(0.4f, 0.05f, 0.2f, 1f)))
    } finally {
      taking = false
      old = null
    }
  }

  fun modifier(page: Color) = Modifier
    .pointerInput(this) {
      awaitPointerEventScope {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          if (event.type == PointerEventType.Press) touch = event.changes.first().position
        }
      }
    }
    .drawWithContent {
      if (taking) {
        layer.record {
          drawRect(page)
          this@drawWithContent.drawContent()
        }
      }
      val picture = old ?: return@drawWithContent drawContent()
      drawImage(picture)
      val radius = hypot(max(touch.x, size.width - touch.x), max(touch.y, size.height - touch.y)) * 1.18f
      path.rewind()
      path.flower(touch, max(2f, radius * open.value), 13, 0.07f, open.value * 2)
      clipPath(path) {
        drawRect(page)
        this@drawWithContent.drawContent()
      }
    }
}

/** The look to show: [dark], but a change of it waits until [Reveal] can open it from the last touch. */
@Composable
internal fun rememberReveal(dark: Boolean): Pair<Boolean, Reveal> {
  val layer = rememberGraphicsLayer()
  val reveal = remember(layer) { Reveal(layer) }
  val still = LocalReduceMotion.current
  var shown by remember { mutableStateOf(dark) }
  LaunchedEffect(dark, still) {
    if (dark != shown) if (still) shown = dark else reveal.run { shown = dark }
  }
  return shown to reveal
}
