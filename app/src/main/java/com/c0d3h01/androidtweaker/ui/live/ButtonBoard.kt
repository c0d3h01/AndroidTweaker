package com.c0d3h01.androidtweaker.ui.live

import android.content.res.Resources
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.ButtonState
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.WidgetAction
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.flower.drawBloom
import com.c0d3h01.androidtweaker.ui.text.short
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What stands for a button that is neither a mode nor the memory. */
private val WidgetAction.icon: ImageVector
  get() = when (this) {
    WidgetAction.APPS -> Icons.Close
    WidgetAction.CACHE -> Icons.Wrench
    else -> Icons.Activity
  }

/** Whether the button stands for something that is on now. */
fun ButtonState.isOn(action: WidgetAction): Boolean = if (action == WidgetAction.OVERLAY) overlay else action.profile != null && action.profile == profile

/** The widgets with buttons. The same code draws them in the app and, as pictures, on the home screen. */
class ButtonBoard(private val measurer: TextMeasurer, private val trait: BloomTrait, private val resources: Resources) {
  /** Which buttons a place has room for. Every row fills the width. */
  class Plan(val actions: List<WidgetAction>, val columns: Int) {
    val rows: List<List<WidgetAction>> = actions.chunked(columns)
  }

  /** [width] and [height] in dp. A small place gets fewer buttons instead of ones that a finger misses. */
  fun plan(width: Float, height: Float, actions: List<WidgetAction>): Plan {
    for (count in minOf(actions.size, if (width < NARROW) 4 else 8) downTo 1) {
      val fitting = (1..count).map { Plan(actions.take(count), it) }.filter { width / it.columns >= LEAST_WIDTH && height / it.rows.size >= LEAST_HEIGHT }
      // Two beside each other in a narrow place and four in a wide one, if the rows then are even.
      val best = if (width < NARROW) 2 else 4
      fitting.filter { it.columns <= best }.ifEmpty { fitting }.maxByOrNull { (if (count % it.columns == 0) 10 else 0) + it.columns }?.let { return it }
    }
    return Plan(actions.take(1), 1)
  }

  /** Fills the whole place. [memory] is the share that is in use. */
  fun DrawScope.draw(look: LiveLook, paint: BoardPaint, state: ButtonState, memory: Float?) {
    val plan = plan(size.width / density, size.height / density, look.actions)
    paint.page?.let { drawRoundRect(it, cornerRadius = CornerRadius(paint.corners.toPx())) }
    val gap = (if (size.width < NARROW.dp.toPx()) 6.dp else 8.dp).toPx()
    val side = minOf((if (size.width < NARROW.dp.toPx()) 14.dp else 20.dp).toPx(), size.width * 0.06f)
    val above = minOf(14.dp.toPx(), size.height * 0.07f)
    val rows = plan.rows.size
    // Buttons grow with the place up to a point, and then stay together in its middle.
    val most = if (look.actions.size == 1) 150.dp else if (rows == 1) 112.dp else 92.dp
    val high = minOf((size.height - 2 * above - (rows - 1) * gap) / rows, most.toPx())
    val top = (size.height - rows * high - (rows - 1) * gap) / 2
    plan.rows.forEachIndexed { y, row ->
      val wide = (size.width - 2 * side - (row.size - 1) * gap) / row.size
      row.forEachIndexed { x, action -> translate(side + x * (wide + gap), top + y * (high + gap)) { button(action, Size(wide, high), look, paint, state, memory) } }
    }
  }

  private fun DrawScope.button(action: WidgetAction, room: Size, look: LiveLook, paint: BoardPaint, state: ButtonState, memory: Float?) {
    val on = state.isOn(action) || state.running == action
    val profile = action.profile
    // Each mode has its own color, unless the user picked one for the whole widget.
    val hue = if (profile != null && look.color == LiveColor.MODE && look.background != LiveBackground.COLOR) paint.base.of(profile).fill else paint.hue
    val back = if (on) paint.hue.copy(alpha = 0.36f) else paint.base.off
    val shape = petal(22.dp, 7.dp).createOutline(room, LayoutDirection.Ltr, this)
    // Without a background of the widget, words still need something behind them.
    if (paint.page == null) drawOutline(shape, paint.base.page.copy(alpha = 0.6f))
    drawOutline(shape, back)

    val note = state.note?.takeIf { it.action == action }
    val words = if (state.running == action) resources.getString(R.string.widget_working) else note?.text ?: resources.getString(action.short).takeIf { look.names }
    val size = minOf(room.width * 0.17f, room.height * 0.17f) / density
    val name = words?.let { line(it, size.coerceIn(10.5f, 17f), if (note?.good == false) paint.base.warn else paint.base.ink.copy(alpha = 0.9f), room.width - 8.dp.toPx()) }
    val below = name?.size?.height ?: 0
    val gap = if (below > 0) 3.dp.toPx() else 0f
    val side = minOf(room.width - 16.dp.toPx(), (room.height - below - gap) * 0.76f, 40.dp.toPx())
    val picture = if (side >= 13.dp.toPx()) side else 0f
    var y = (room.height - picture - gap - below) / 2
    if (picture > 0) {
      translate((room.width - picture) / 2, y) {
        if (profile != null) inset(0f, 0f, this.size.width - picture, this.size.height - picture) {
          drawBloom(BloomFrame(profile.bloom, trait, 100f, if (picture > 64.dp.toPx()) 100 else 40), Path(), paint.base.off) { _, part -> if (part == SeedPart.HEART) paint.base.heart else hue }
        }
        // It fills up with what is in use.
        else if (action == WidgetAction.MEMORY) ring(picture, memory ?: 0.64f, hue, paint)
        else icon(action.icon, picture, paint.base.ink)
      }
    }
    y += picture + gap
    if (name != null) drawText(name, topLeft = Offset((room.width - name.size.width) / 2, y))
  }

  private fun DrawScope.ring(side: Float, share: Float, hue: Color, paint: BoardPaint) = repeat(16) { i ->
    val angle = (-PI / 2 + 2 * PI * i / 16).toFloat()
    val color = if (i == 0) paint.base.heart else if (i / 16f < share) hue else paint.base.off
    drawCircle(color, side * 0.045f, Offset(side * (0.5f + 0.42f * cos(angle)), side * (0.5f + 0.42f * sin(angle))))
  }

  /** A line icon, a little smaller than the patterns beside it. It also has to be drawn where there is no composition. */
  private fun DrawScope.icon(icon: ImageVector, room: Float, color: Color) {
    val side = room * 0.74f
    val lines = icon.root.filterIsInstance<VectorPath>()
    translate((room - side) / 2, (room - side) / 2) {
      scale(side / icon.viewportWidth, Offset.Zero) {
        lines.forEach { drawPath(PathParser().addPathNodes(it.pathData).toPath(), color, style = Stroke(it.strokeLineWidth, cap = it.strokeLineCap, join = it.strokeLineJoin)) }
      }
    }
  }

  /** One line that gets smaller before it is cut. The place decides its size, not the font size of the system. */
  private fun DrawScope.line(words: String, size: Float, color: Color, width: Float): TextLayoutResult {
    fun at(size: Float) = measurer.measure(
      AnnotatedString(words), Type.label.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.SemiBold, color = color),
      TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = width.toInt().coerceAtLeast(1)),
      layoutDirection = LayoutDirection.Ltr, density = Density(density, 1f),
    )
    var now = size
    var line = at(now)
    while (line.hasVisualOverflow && now > 9f) {
      now -= 0.5f
      line = at(now)
    }
    return line
  }

  private companion object {
    const val LEAST_WIDTH = 74f
    const val LEAST_HEIGHT = 42f
    /** A place that is half as wide as the screen. */
    const val NARROW = 240
  }
}
