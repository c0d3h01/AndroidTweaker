package com.c0d3h01.androidtweaker.ui.live

import android.content.res.Resources
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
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
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.ui.components.flower.drawBloom
import com.c0d3h01.androidtweaker.ui.text.short
import com.c0d3h01.androidtweaker.ui.theme.Type
import kotlin.math.roundToInt

private val WidgetAction.shape: BloomShape
  get() = profile?.bloom ?: when (this) {
    WidgetAction.APPS -> BloomShape(85f, 1.3f, 0.48f, 0.8f)
    WidgetAction.CACHE -> BloomShape(138.4f, 0.9f, 0.52f, 0.4f)
    WidgetAction.OVERLAY -> BloomShape(151.1f, 0.35f, 0.62f, 0.1f)
    else -> BloomShape(137.508f, 0.2f, 0.7f, 0f)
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
    for (count in actions.size downTo 1) {
      val fitting = (1..count).map { Plan(actions.take(count), it) }.filter { width / it.columns >= LEAST_WIDTH && height / it.rows.size >= LEAST_HEIGHT }
      // Even rows look better than slightly larger buttons.
      fitting.maxByOrNull { minOf(width / it.columns, height / it.rows.size) * if (count % it.columns == 0) 1f else 0.75f }?.let { return it }
    }
    return Plan(actions.take(1), 1)
  }

  /** Fills the whole place. [memory] is the share that is in use. */
  fun DrawScope.draw(look: LiveLook, paint: BoardPaint, state: ButtonState, memory: Float?) {
    val plan = plan(size.width / density, size.height / density, look.actions)
    paint.page?.let { drawRoundRect(it, cornerRadius = CornerRadius(paint.corners.toPx())) }
    val edge = 3.dp.toPx()
    val high = (size.height - 2 * edge) / plan.rows.size
    plan.rows.forEachIndexed { y, row ->
      val wide = (size.width - 2 * edge) / row.size
      row.forEachIndexed { x, action ->
        translate(edge + x * wide + edge, edge + y * high + edge) { button(action, Size(wide - 2 * edge, high - 2 * edge), look, paint, state, memory) }
      }
    }
  }

  private fun DrawScope.button(action: WidgetAction, room: Size, look: LiveLook, paint: BoardPaint, state: ButtonState, memory: Float?) {
    val on = state.isOn(action) || state.running == action
    val profile = action.profile
    // Each mode has its own color, unless the user picked one for the whole widget.
    val hue = if (profile != null && look.color == LiveColor.MODE && look.background != LiveBackground.COLOR) paint.base.of(profile).fill else paint.hue
    val back = if (on) hue.copy(alpha = 0.26f) else paint.base.off.copy(alpha = paint.base.off.alpha * 0.45f)
    val corner = CornerRadius(minOf((paint.corners - 5.dp).toPx().coerceAtLeast(0f), room.minDimension / 2))
    // Without a background of the widget, words still need something behind them.
    if (paint.page == null) drawRoundRect(paint.base.page.copy(alpha = 0.6f), size = room, cornerRadius = corner)
    drawRoundRect(back, size = room, cornerRadius = corner)

    val note = state.note?.takeIf { it.action == action }
    val words = if (state.running == action) resources.getString(R.string.widget_working) else note?.text ?: resources.getString(action.short).takeIf { look.names }
    val size = minOf(room.width * 0.17f, room.height * 0.17f) / density
    val name = words?.let { line(it, size.coerceIn(10.5f, 17f), if (note?.good == false) paint.base.warn else if (on || note != null) paint.base.ink else paint.base.ink2, room.width - 8.dp.toPx()) }
    val detail = if (action == WidgetAction.MEMORY && memory != null && look.names && room.height > 84.dp.toPx())
      line(resources.getString(R.string.widget_memory_used, (memory * 100).roundToInt()), (size * 0.8f).coerceIn(10f, 13f), paint.base.ink2, room.width - 8.dp.toPx()) else null

    val below = (name?.size?.height ?: 0) + (detail?.size?.height ?: 0)
    val gap = if (below > 0) 3.dp.toPx() else 0f
    val side = minOf(room.width - 12.dp.toPx(), (room.height - below - gap) * if (below > 0) 0.88f else 0.82f)
    val picture = if (side >= 13.dp.toPx()) side else 0f
    var y = (room.height - picture - gap - below) / 2
    if (picture > 0) {
      // What only does something is never off. The one for memory fills up with it.
      val lit = on || (profile == null && action != WidgetAction.OVERLAY)
      val share = if (action == WidgetAction.MEMORY && memory != null) memory * 100 else 100f
      val frame = BloomFrame(action.shape, trait, share, if (picture > 64.dp.toPx()) 100 else 40)
      translate((room.width - picture) / 2, y) {
        inset(0f, 0f, this.size.width - picture, this.size.height - picture) {
          drawBloom(frame, Path(), paint.base.off) { _, part -> if (!lit) paint.base.resting else if (part == SeedPart.HEART) paint.base.heart else hue }
        }
      }
    }
    y += picture + gap
    listOfNotNull(name, detail).forEach {
      drawText(it, topLeft = Offset((room.width - it.size.width) / 2, y))
      y += it.size.height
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
  }
}
