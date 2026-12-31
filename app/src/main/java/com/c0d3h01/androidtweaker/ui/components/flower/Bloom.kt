package com.c0d3h01.androidtweaker.ui.components.flower

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.layOut
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.LocalTrait
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** A small, still pattern. Gray without a [color]. Screen readers skip it. */
@Composable
fun Bloom(shape: BloomShape, color: Color?, modifier: Modifier = Modifier, count: Int = 55, lit: Float = 100f, trait: BloomTrait = LocalTrait.current) {
  val paint = LocalPaint.current
  val petals by animateColorAsState(color ?: paint.resting, Motion.fade(500), label = "bloomPetals")
  val heart by animateColorAsState(if (color != null) paint.heart else paint.resting, Motion.fade(500), label = "bloomHeart")
  val path = remember { Path() }
  Canvas(modifier.aspectRatio(1f).clearAndSetSemantics {}) {
    drawBloom(BloomFrame(shape, trait, lit, count), path, paint.off) { _, part -> if (part == SeedPart.HEART) heart else petals }
  }
}

/** The same trait on every phone, so that a page keeps the pattern that people know it by. */
private val glyphTrait = BloomTrait.of(3)

/** The pattern of one page, in the color of the profile that runs while the page changes something. */
@Composable
fun Glyph(shape: BloomShape, on: Boolean, size: Dp, modifier: Modifier = Modifier) =
  Bloom(shape, LocalPaint.current.mode.fill.takeIf { on }, modifier.size(size), 34, trait = glyphTrait)

/** Draws [frame] with one path per seed: small convex shapes are what the GPU draws fastest. */
internal fun DrawScope.drawBloom(frame: BloomFrame, path: Path, off: Color, paint: (index: Int, part: SeedPart) -> Color) {
  translate(size.width / 2, size.height / 2) {
    frame.layOut(size.minDimension) { index, x, y, angle, halfLength, halfWidth, opening, part ->
      val color = if (part == SeedPart.OFF) off else paint(index, part)
      if (opening < 0.01f) drawCircle(color, max(halfLength, halfWidth), Offset(x, y)) else {
        path.petal(x, y, angle, halfLength, halfWidth, opening)
        drawPath(path, color)
      }
    }
  }
}

/** A dot when [opening] is 0, and a petal with a pointed base as it grows. */
private fun Path.petal(x: Float, y: Float, angle: Float, length: Float, width: Float, opening: Float) {
  val c = cos(angle)
  val s = sin(angle)
  fun mix(from: Float, to: Float) = from + (to - from) * opening
  fun curve(ax: Float, ay: Float, bx: Float, by: Float, tx: Float, ty: Float) =
    cubicTo(x + ax * c - ay * s, y + ax * s + ay * c, x + bx * c - by * s, y + bx * s + by * c, x + tx * c - ty * s, y + tx * s + ty * c)
  val middle = 0.2f * length * opening
  val shoulder = length * mix(-0.552f, -0.28f)
  val baseX = length * mix(-1f, -0.52f)
  val baseY = width * mix(0.552f, 0.26f)
  val tip = middle + 0.552f * (length - middle)
  rewind()
  moveTo(x - length * c, y - length * s)
  curve(baseX, -baseY, shoulder, -width, middle, -width)
  curve(tip, -width, length, -0.552f * width, length, 0f)
  curve(length, 0.552f * width, tip, width, middle, width)
  curve(shoulder, width, baseX, baseY, -length, 0f)
  close()
}
