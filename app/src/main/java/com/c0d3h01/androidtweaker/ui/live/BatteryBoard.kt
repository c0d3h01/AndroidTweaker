package com.c0d3h01.androidtweaker.ui.live

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.domain.live.LiveLevel
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.drawBloom
import com.c0d3h01.androidtweaker.ui.theme.Type

/** The battery widget: the flower of Home with one seed for each percent, and words beside or below it. */
fun DrawScope.drawBatteryFlower(level: Int?, status: String, details: String, profile: Profile?, trait: BloomTrait, paint: BoardPaint, measurer: TextMeasurer) {
  paint.page?.let { drawRoundRect(it, cornerRadius = CornerRadius(paint.corners.toPx())) }
  val ink = paint.base.ink
  val quiet = paint.base.ink2
  val hue = paint.of(if (level == null || level > 20) LiveLevel.CALM else if (level > 10) LiveLevel.WARM else LiveLevel.HOT)
  val edge = 12.dp.toPx()
  val beside = size.width > size.height * 1.45f
  // Words and flower share the height when they stand above each other.
  val side = if (beside) minOf(size.height - 2 * edge, size.width * 0.5f) else minOf(size.width - 2 * edge, (size.height - 2 * edge) * 0.66f)
  if (side <= 0) return
  val left = if (beside) edge else (size.width - side) / 2
  val top = if (beside) (size.height - side) / 2 else edge
  inset(left, top, size.width - left - side, size.height - top - side) {
    drawBloom(BloomFrame((profile ?: Profile.BALANCED).bloom, trait, (level ?: 0).toFloat(), 100), Path(), paint.base.off) { _, part -> if (part == SeedPart.HEART) paint.base.heart else hue }
  }
  // The words grow with the widget, not with the font size of the system: they have to fit.
  val unit = Density(density, 1f)
  val room = if (beside) size.width - left - side - 2 * edge else size.width - 2 * edge
  fun words(text: String, style: TextStyle, most: Float, color: Color) = run {
    fun at(scale: Float) = measurer.measure(text, style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale, color = color), softWrap = false, maxLines = 1, layoutDirection = LayoutDirection.Ltr, density = unit)
    val natural = at(most)
    if (natural.size.width <= room) natural else at(most * room / natural.size.width)
  }
  val number = Type.name.copy(fontSize = 34.sp, lineHeight = 38.sp)
  val shown = "${level ?: "—"}%"
  if (beside) {
    val scale = (size.height / 130.dp.toPx()).coerceIn(0.6f, 1.6f)
    val lines = listOf(words(shown, number, scale, ink), words(status, Type.value, scale * 0.95f, hue), words(details, Type.label, scale * 0.95f, quiet))
    var y = (size.height - lines.sumOf { it.size.height }) / 2
    lines.forEach {
      drawText(it, topLeft = Offset(left + side + edge, y))
      y += it.size.height
    }
  } else {
    val scale = (size.height / 170.dp.toPx()).coerceIn(0.55f, 1.6f)
    val lines = listOf(words(shown, number, scale * 0.72f, ink), words(details, Type.label, scale * 0.85f, quiet))
    val high = lines.sumOf { it.size.height }
    var y = top + side + (size.height - top - side - high).coerceAtLeast(0f) / 2
    lines.forEach {
      drawText(it, topLeft = Offset((size.width - it.size.width) / 2, y))
      y += it.size.height
    }
  }
}
