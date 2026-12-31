package com.c0d3h01.androidtweaker.ui.live

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.live.LiveCell
import com.c0d3h01.androidtweaker.domain.live.LiveLevel
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.flower.drawBloom
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The name beside a value, as short as it can be. */
@get:StringRes val Reading.short: Int
  get() = when (this) {
    Reading.FPS -> R.string.live_short_fps
    Reading.CPU, Reading.CPU_CLOCK, Reading.CPU_TEMP -> R.string.live_short_cpu
    Reading.GPU, Reading.GPU_CLOCK, Reading.GPU_TEMP -> R.string.live_short_gpu
    Reading.RAM -> R.string.live_short_ram
    Reading.POWER -> R.string.live_short_power
    Reading.BATTERY -> R.string.live_short_battery
    Reading.BATTERY_TEMP -> R.string.live_short_battery_temp
    Reading.NETWORK -> R.string.live_short_network
  }

/** Something that is laid out and only has to be drawn. */
class Board(val size: Size, val draw: DrawScope.() -> Unit)

/**
 * Lays out live values. The overlay, the widgets and the preview in the app all draw through
 * this, so what the preview shows is what comes on the screen.
 */
class LiveBoard(
  private val measurer: TextMeasurer, private val density: Density, private val profile: Profile? = null,
  private val trait: BloomTrait = BloomTrait.of(BloomTrait.DEFAULT_SEED), private val name: (Reading) -> String,
) {
  /** As large as its content, at the size of the [look]. */
  fun natural(cells: List<LiveCell>, look: LiveLook, paint: BoardPaint, history: List<Float?>): Board {
    val columns = when (look.style) {
      LiveStyle.RINGS -> minOf(cells.size, 4)
      LiveStyle.LIST, LiveStyle.DOTS -> 1
      else -> 2
    }
    return Sheet(look, paint, look.size / 100f, widget = false).board(cells, history, columns, null)
  }

  /**
   * Fills [room]. A small place shows fewer readings instead of tiny ones, the first one always; a
   * larger place gets larger words up to a point, and then longer charts and more seeds.
   */
  fun fit(room: Size, cells: List<LiveCell>, look: LiveLook, paint: BoardPaint, history: List<Float?>): Board {
    val sheet = Sheet(look, paint, 1f, widget = true)
    var best = Plan(cells.take(1), 1, 0f)
    for (count in cells.size downTo 1) {
      val shown = cells.take(count)
      best = columns(look.style, count).map { across ->
        val size = sheet.board(shown, history, across, null).size
        Plan(shown, across, minOf(room.width / size.width, room.height / size.height))
      }.maxBy { it.scale }
      if (best.scale >= READABLE) break
    }
    // Too narrow for this style even with one reading. A ring needs the least room.
    if (best.scale < READABLE && look.style != LiveStyle.RINGS) return fit(room, cells, look.copy(style = LiveStyle.RINGS), paint, history)
    val most = if (look.style in GROWING) 1.6f else 2.4f
    return Sheet(look, paint, best.scale.coerceIn(0.3f, most), widget = true).board(best.cells, history, best.columns, room)
  }

  private class Plan(val cells: List<LiveCell>, val columns: Int, val scale: Float)

  /** The ways to lay out a widget. See [Sheet.board] for what they mean. */
  private fun columns(style: LiveStyle, count: Int): IntRange = when (style) {
    LiveStyle.RINGS, LiveStyle.TILES -> 1..count
    LiveStyle.LIST, LiveStyle.DOTS -> 1..minOf(2, count)
    LiveStyle.ORBIT, LiveStyle.BIG -> 1..2
    LiveStyle.BLOOM -> 1..3
    else -> 1..1
  }

  /** A part of the board. It gets the width that all of them share, and the height that is left when it is [growing]. */
  private class Part(val width: Float, val height: Float, val growing: Boolean = false, val draw: DrawScope.(width: Float, height: Float) -> Unit)

  private inner class Sheet(val look: LiveLook, val paint: BoardPaint, scale: Float, val widget: Boolean) {
    // The size is the user's choice here, so the font size of the system doesn't come on top.
    val unit = Density(density.density * scale, 1f)
    val shadow = if (paint.page == null) Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.dp.px), 4.dp.px) else null
    val quiet = if (paint.page == null) Color(0xFFDCE2E5) else paint.base.ink2
    val off = if (paint.page == null) Color(0xFF8A959B) else paint.base.off

    val Dp.px: Float get() = value * unit.density

    fun text(words: AnnotatedString, style: TextStyle): TextLayoutResult =
      measurer.measure(words, style.copy(shadow = shadow), softWrap = false, maxLines = 1, layoutDirection = LayoutDirection.Ltr, density = unit)

    fun label(cell: LiveCell, size: Float, color: Color = quiet) =
      text(AnnotatedString(name(cell.reading)), Type.label.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.SemiBold, color = color))

    /** The number with its small unit, and the width that it keeps. */
    fun value(cell: LiveCell, size: Float, unitSize: Float = size * 0.72f): Pair<TextLayoutResult, Float> {
      val style = Type.strong.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontWeight = FontWeight.ExtraBold)
      fun of(number: String) = text(
        buildAnnotatedString {
          withStyle(SpanStyle(paint.number(cell.value.level))) { append(number) }
          if (cell.value.unit.isNotEmpty()) withStyle(SpanStyle(quiet, unitSize.sp, FontWeight.SemiBold)) {
            if (cell.value.unit.length > 1) append("\u2009")
            append(cell.value.unit)
          }
        },
        style,
      )
      val shown = of(cell.value.number)
      return shown to maxOf(shown.size.width, of(cell.reading.widest).size.width).toFloat()
    }

    fun board(cells: List<LiveCell>, history: List<Float?>, columns: Int, room: Size?): Board {
      val line = look.style == LiveStyle.LINE
      val side = (if (line) 12.dp else 14.dp).px
      val above = (if (line) 6.dp else 11.dp).px
      val gap = (if (look.style == LiveStyle.RINGS || look.style == LiveStyle.TILES) 8.dp else 4.dp).px
      val parts = when (look.style) {
        LiveStyle.LINE -> listOf(slim(cells))
        LiveStyle.LIST -> grid(rows(cells), columns)
        LiveStyle.DOTS -> grid(cells.map(::dots), columns)
        // In a widget, a last row with fewer of them still fills the width.
        LiveStyle.RINGS -> cells.chunked(columns.coerceAtLeast(1)).map { rings(it, if (widget) it.size else columns) }
        LiveStyle.CHART -> listOfNotNull(cells.firstOrNull()?.let { chart(it, history) }) + rows(cells.drop(1))
        LiveStyle.BIG -> listOfNotNull(cells.firstOrNull()?.let { big(it, if (widget) 40f else 46f) }) + cells.drop(1).let { if (columns == 1) rows(it) else it.chunked(3).map(::slim) }
        LiveStyle.TILES -> cells.chunked(columns.coerceAtLeast(1)).map { tiles(it, if (widget) it.size else columns) }
        LiveStyle.STEMS -> listOf(stems(cells))
        LiveStyle.ORBIT -> cells.take(4).let { shown -> beside(columns, legend(shown)) { side -> orbit(shown, side) } }
        LiveStyle.BLOOM -> cells.firstOrNull()?.let { first ->
          // The third way is the smallest: also the first one is only a line.
          beside(columns, if (columns == 3) rows(cells) else listOf(big(first, 30f)) + rows(cells.drop(1))) { side -> flower(first, side) }
        }.orEmpty()
      }
      val high = parts.sumOf { it.height.toDouble() }.toFloat() + gap * (parts.size - 1).coerceAtLeast(0)
      val own = Size((parts.maxOfOrNull { it.width } ?: 0f) + 2 * side, high + 2 * above)
      val size = room ?: own
      return Board(size) {
        paint.page?.let { page ->
          val soft = if (room != null) paint.corners else if (line) 15.dp else 22.dp
          drawOutline(petal(soft, if (room != null) paint.corners else 6.dp).createOutline(size, LayoutDirection.Ltr, if (room != null) this@LiveBoard.density else unit), page)
        }
        val width = size.width - 2 * side
        val left = (size.height - high - 2 * above).coerceAtLeast(0f)
        val growing = parts.count { it.growing }
        val more = if (growing > 0) left / growing else 0f
        // Lines stay together, so that they are still read as one thing.
        val apart = if (growing > 0 || parts.size < 2) 0f else minOf(left / (parts.size + 1), 12.dp.px)
        var y = (size.height - high - more * growing - apart * (parts.size - 1)) / 2
        parts.forEach { part ->
          val height = part.height + if (part.growing) more else 0f
          translate(side, y) { part.draw(this, width, height) }
          y += height + gap + apart
        }
      }
    }

    fun slim(cells: List<LiveCell>): Part {
      val pieces = cells.map { cell -> (if (look.names) label(cell, 11.5f, paint.of(cell.value.level)) else null) to value(cell, 14f) }
      val inner = 4.dp.px
      val between = 11.dp.px
      val widths = pieces.map { (name, value) -> (name?.let { it.size.width + inner } ?: 0f) + value.second }
      val high = pieces.maxOfOrNull { it.second.first.size.height }?.toFloat() ?: 0f
      return Part(widths.sum() + between * (pieces.size - 1).coerceAtLeast(0), high) { width, _ ->
        var x = (width - widths.sum() - between * (pieces.size - 1)) / 2
        pieces.forEachIndexed { i, (name, value) ->
          var at = x
          if (name != null) {
            // Both stand on the same line.
            drawText(name, topLeft = Offset(at, value.first.firstBaseline - name.firstBaseline))
            at += name.size.width + inner
          }
          drawText(value.first, topLeft = Offset(at, 0f))
          x += widths[i] + between
        }
      }
    }

    /** Lines beside each other, where one below the other would leave the width empty. */
    fun grid(lines: List<Part>, columns: Int): List<Part> {
      if (columns < 2) return lines
      val between = 24.dp.px
      val widest = lines.maxOfOrNull { it.width } ?: 0f
      return lines.chunked(columns).map { row ->
        Part(columns * widest + (columns - 1) * between, row.maxOf { it.height }) { full, height ->
          val width = (full - (columns - 1) * between) / columns
          row.forEachIndexed { i, line -> translate(i * (width + between), 0f) { line.draw(this, width, height) } }
        }
      }
    }

    fun rows(cells: List<LiveCell>): List<Part> = cells.map { cell ->
      val name = if (look.names) label(cell, 12.5f) else null
      val (value, width) = value(cell, 14.5f)
      Part((name?.let { it.size.width + 16.dp.px } ?: 0f) + width, value.size.height.toFloat()) { full, _ ->
        if (name != null) drawText(name, topLeft = Offset(0f, value.firstBaseline - name.firstBaseline))
        drawText(value, topLeft = Offset(if (name == null) 0f else full - value.size.width, 0f))
      }
    }

    fun dots(cell: LiveCell): Part {
      val name = if (look.names) label(cell, 12.5f) else null
      val (value, valueWidth) = value(cell, 14f)
      val nameWidth = if (look.names) 34.dp.px.coerceAtLeast(name?.size?.width?.toFloat() ?: 0f) else 0f
      val room = if (widget) valueWidth else valueWidth.coerceAtLeast(46.dp.px)
      val gap = 8.dp.px
      val start = nameWidth + if (look.names) gap else 0f
      return Part(start + (if (widget) 40 else 80).dp.px + gap + room, value.size.height.toFloat()) { full, _ ->
        if (name != null) drawText(name, topLeft = Offset(0f, value.firstBaseline - name.firstBaseline))
        val meter = full - start - gap - room
        val count = (meter / 8.dp.px).toInt().coerceAtLeast(1)
        val pitch = meter / count
        repeat(count) { i ->
          val lit = ((cell.value.share ?: 0f) * count - i).coerceIn(0f, 1f)
          drawCircle(if (lit > 0.05f) paint.of(cell.value.level) else off, (1.5f + 1.8f * lit).dp.px, Offset(start + (i + 0.5f) * pitch, value.size.height / 2f))
        }
        drawText(value, topLeft = Offset(full - value.size.width, 0f))
      }
    }

    fun rings(cells: List<LiveCell>, columns: Int): Part {
      val side = 58.dp.px
      val between = 8.dp.px
      val names = cells.map { if (look.names) label(it, 11.5f) else null }
      val below = names.maxOfOrNull { it?.size?.height ?: 0 } ?: 0
      return Part(columns * side + (columns - 1) * between, side + below + if (below > 0) 1.dp.px else 0f) { full, _ ->
        val cell = (full + between) / columns
        cells.forEachIndexed { i, shown ->
          val middle = Offset(cell * i + (cell - between) / 2, side / 2)
          ring(shown, middle)
          names[i]?.let { drawText(it, topLeft = Offset(middle.x - it.size.width / 2f, side + 1.dp.px)) }
        }
      }
    }

    private fun DrawScope.ring(cell: LiveCell, middle: Offset) {
      val count = 16
      repeat(count) { i ->
        val angle = (-PI / 2 + 2 * PI * i / count).toFloat()
        val lit = ((cell.value.share ?: 0f) * count - i).coerceIn(0f, 1f)
        val color = if (lit <= 0.05f) off else if (i == 0) paint.base.heart else paint.of(cell.value.level)
        drawCircle(color, (1.6f + 1.9f * lit).dp.px, middle + Offset(24.5.dp.px * cos(angle), 24.5.dp.px * sin(angle)))
      }
      // A long unit stands below its number, where the ring is still wide enough.
      val long = cell.value.unit.length > 1
      val number = value(if (long) cell.copy(value = cell.value.copy(unit = "")) else cell, 16f).first
      val unit = if (long) text(AnnotatedString(cell.value.unit), Type.label.copy(fontSize = 9.sp, lineHeight = 10.sp, color = quiet)) else null
      val high = number.size.height + (unit?.size?.height ?: 0) * 0.8f
      drawText(number, topLeft = Offset(middle.x - number.size.width / 2f, middle.y - high / 2))
      if (unit != null) drawText(unit, topLeft = Offset(middle.x - unit.size.width / 2f, middle.y + high / 2 - unit.size.height))
    }

    /** A square picture with [lines] below it, or beside it with two [columns]. In a widget it takes the room that the lines leave. */
    fun beside(columns: Int, lines: List<Part>, picture: DrawScope.(side: Float) -> Unit): List<Part> {
      val least = (if (widget) 60 else 104).dp.px
      if (columns != 2) return listOf(
        Part(least, least + 4.dp.px, growing = widget) { full, height ->
          val side = minOf(full, height - 4.dp.px)
          translate((full - side) / 2, 0f) { picture(side) }
        },
      ) + lines
      val gap = 4.dp.px
      val between = 16.dp.px
      val high = lines.sumOf { it.height.toDouble() }.toFloat() + gap * (lines.size - 1).coerceAtLeast(0)
      val wide = lines.maxOfOrNull { it.width } ?: 0f
      return listOf(Part(least + between + wide, maxOf(least, high), growing = widget) { full, height ->
        val side = minOf(height, full - between - wide)
        // A name far away from its value is hard to read.
        val line = minOf(full - side - between, wide * 1.7f)
        val start = (full - side - between - line) / 2
        translate(start, (height - side) / 2) { picture(side) }
        var y = (height - high) / 2
        lines.forEach { part ->
          translate(start + side + between, y) { part.draw(this, line, part.height) }
          y += part.height + gap
        }
      })
    }

    fun big(cell: LiveCell, size: Float): Part {
      val name = if (look.names) label(cell, 13f, paint.of(cell.value.level)) else null
      val (value, width) = value(cell, size, size * 0.42f)
      val above = name?.size?.height?.toFloat() ?: 0f
      return Part(maxOf(width, name?.size?.width?.toFloat() ?: 0f), above + value.size.height) { full, _ ->
        if (name != null) drawText(name, topLeft = Offset((full - name.size.width) / 2, 0f))
        drawText(value, topLeft = Offset((full - value.size.width) / 2, above))
      }
    }

    fun tiles(cells: List<LiveCell>, columns: Int): Part {
      val pad = 11.dp.px
      val between = 8.dp.px
      val shown = cells.map { cell -> (if (look.names) label(cell, 11.5f, paint.of(cell.value.level)) else null) to value(cell, 20f, 11f) }
      val widest = shown.maxOfOrNull { (name, value) -> maxOf(value.second, name?.size?.width?.toFloat() ?: 0f) } ?: 0f
      val side = maxOf(widest + 2 * pad, 72.dp.px)
      val above = shown.maxOfOrNull { it.first?.size?.height ?: 0 } ?: 0
      val high = above + (shown.maxOfOrNull { it.second.first.size.height } ?: 0) + 1.4f * pad
      return Part(columns * side + (columns - 1) * between, high, growing = widget) { full, height ->
        val width = (full - (columns - 1) * between) / columns
        val top = 0.7f * pad + (height - high) / 2
        shown.forEachIndexed { i, (name, value) ->
          val x = i * (width + between)
          drawRoundRect(off.copy(alpha = off.alpha * 0.45f), Offset(x, 0f), Size(width, height), CornerRadius(minOf(paint.corners.px * 0.6f, height / 2)))
          if (name != null) drawText(name, topLeft = Offset(x + pad, top))
          drawText(value.first, topLeft = Offset(x + pad, top + above))
        }
      }
    }

    fun stems(cells: List<LiveCell>): Part {
      val least = if (widget) 5 else 9
      val pitch = 7.dp.px
      val shown = cells.map { cell -> (if (look.names) label(cell, 11f) else null) to value(cell, 13f, 9f) }
      val side = maxOf(shown.maxOfOrNull { (name, value) -> maxOf(value.second, name?.size?.width?.toFloat() ?: 0f) } ?: 0f, 30.dp.px) + 8.dp.px
      val words = shown.maxOfOrNull { (name, value) -> value.first.size.height + (name?.size?.height ?: 0) } ?: 0
      return Part(side * cells.size, least * pitch + 3.dp.px + words, growing = widget) { full, height ->
        val rows = ((height - 3.dp.px - words) / pitch + 0.01f).toInt().coerceAtLeast(least)
        val width = full / cells.size.coerceAtLeast(1)
        cells.forEachIndexed { i, cell ->
          val middle = (i + 0.5f) * width
          val tall = (cell.value.share ?: 0f) * rows
          repeat(rows) { row ->
            val lit = (tall - row).coerceIn(0f, 1f)
            val top = lit > 0.05f && tall <= row + 1
            val y = (rows - row - 0.5f) * pitch
            val color = if (top) paint.base.heart else if (lit > 0.05f) paint.of(cell.value.level) else off
            // Pairs that lean to both sides, as leaves do, and one seed at the tip.
            if (top) drawCircle(color, 3.2.dp.px, Offset(middle, y)) else for (way in intArrayOf(-1, 1)) drawCircle(color, (1.5f + 1.3f * lit).dp.px, Offset(middle + way * 3.8.dp.px, y))
          }
          val (name, value) = shown[i]
          val below = rows * pitch + 3.dp.px
          drawText(value.first, topLeft = Offset(middle - value.first.size.width / 2f, below))
          if (name != null) drawText(name, topLeft = Offset(middle - name.size.width / 2f, below + value.first.size.height))
        }
      }
    }

    /** Rings and their words share these colors. */
    private fun tone(cell: LiveCell, place: Int): Color =
      if (cell.value.level != LiveLevel.CALM) paint.of(cell.value.level) else lerp(paint.hue, if (paint.base.dark) Color.Black else Color.White, 0.17f * place)

    fun legend(cells: List<LiveCell>): List<Part> = cells.mapIndexed { i, cell ->
      val row = rows(listOf(cell)).single()
      val dot = 14.dp.px
      Part(row.width + dot, row.height) { full, height ->
        drawCircle(tone(cell, i), 3.5.dp.px, Offset(3.5.dp.px, row.height / 2))
        translate(dot, 0f) { row.draw(this, full - dot, height) }
      }
    }

    fun DrawScope.orbit(cells: List<LiveCell>, side: Float) {
      val step = side / 2 / 4.6f
      cells.forEachIndexed { i, cell ->
        val radius = side / 2 - step * (i + 0.4f)
        val count = (2 * PI * radius / (step * 0.78f)).toInt().coerceAtLeast(6)
        repeat(count) { seed ->
          val angle = (-PI / 2 + 2 * PI * seed / count).toFloat()
          val lit = ((cell.value.share ?: 0f) * count - seed).coerceIn(0f, 1f)
          val color = if (lit <= 0.05f) off else if (seed == 0) paint.base.heart else tone(cell, i)
          drawCircle(color, step * (0.15f + 0.19f * lit), Offset(side / 2 + radius * cos(angle), side / 2 + radius * sin(angle)))
        }
      }
    }

    fun DrawScope.flower(cell: LiveCell, side: Float) {
      val frame = BloomFrame((profile ?: Profile.BALANCED).bloom, trait, 100 * (cell.value.share ?: 0f), 100)
      inset(0f, 0f, size.width - side, size.height - side) {
        drawBloom(frame, Path(), off) { _, part -> if (part == SeedPart.HEART) paint.base.heart else paint.of(cell.value.level) }
      }
    }

    fun chart(cell: LiveCell, history: List<Float?>): Part {
      val name = if (look.names) label(cell, 13f) else null
      val (value, valueWidth) = value(cell, 30f, 14f)
      val top = value.size.height + 5.dp.px
      val natural = maxOf((if (widget) 110 else 144).dp.px, valueWidth + (name?.let { it.size.width + 10.dp.px } ?: 0f))
      return Part(natural, top + 34.dp.px, growing = widget) { full, height ->
        drawText(value, topLeft = Offset.Zero)
        if (name != null) drawText(name, topLeft = Offset(full - name.size.width, value.firstBaseline - name.firstBaseline))
        val step = full / history.size.coerceAtLeast(1)
        val bar = step * 0.62f
        history.forEachIndexed { x, share ->
          val color = if (share == null) off else if (x == history.lastIndex) paint.base.heart else paint.of(cell.value.level)
          val tall = maxOf(bar, (share ?: 0f).coerceIn(0f, 1f) * (height - top))
          drawRoundRect(color, Offset((x + 0.5f) * step - bar / 2, height - tall), Size(bar, tall), CornerRadius(bar / 2))
        }
      }
    }
  }

  private companion object {
    /** Below this share of the usual size, words are too small to read on a home screen. */
    const val READABLE = 0.85f
    /** Styles that fill a large place with more of the picture, not with ever larger words. */
    val GROWING = setOf(LiveStyle.CHART, LiveStyle.TILES, LiveStyle.STEMS, LiveStyle.ORBIT, LiveStyle.BLOOM)
  }
}
