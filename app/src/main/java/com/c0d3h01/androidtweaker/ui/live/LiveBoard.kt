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
import androidx.compose.ui.graphics.luminance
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
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveCell
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveHistory
import com.c0d3h01.androidtweaker.domain.live.LiveLevel
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.live.LiveStyle
import com.c0d3h01.androidtweaker.domain.live.Reading
import com.c0d3h01.androidtweaker.domain.pattern.BloomFrame
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.pattern.SeedPart
import com.c0d3h01.androidtweaker.domain.pattern.bloom
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.drawBloom
import com.c0d3h01.androidtweaker.ui.theme.DarkPaint
import com.c0d3h01.androidtweaker.ui.theme.LightPaint
import com.c0d3h01.androidtweaker.ui.theme.Paint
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
    Reading.BATTERY, Reading.BATTERY_TEMP -> R.string.live_short_battery
    Reading.NETWORK -> R.string.live_short_network
  }

/** The colors of one board. */
class BoardPaint(val base: Paint, val hue: Color, val page: Color?, private val warns: Boolean, val corners: Dp = 26.dp) {
  fun of(level: LiveLevel): Color = if (!warns) hue else when (level) {
    LiveLevel.CALM -> hue
    LiveLevel.WARM -> base.warn
    LiveLevel.HOT -> base.bad
  }

  /** Numbers stay plain until there is a reason to look. */
  fun number(level: LiveLevel): Color = if (!warns || level == LiveLevel.CALM) base.ink else of(level)
}

fun LiveLook.paint(profile: Profile?, night: Boolean): BoardPaint {
  val dark = when (background) {
    LiveBackground.DARK, LiveBackground.NONE, LiveBackground.COLOR -> true
    LiveBackground.LIGHT -> false
    LiveBackground.PHONE -> night
  }
  val base = if (dark) DarkPaint else LightPaint
  val shade = when (color) {
    LiveColor.MODE -> base.of(profile).fill
    LiveColor.TEAL -> base.battery.fill
    LiveColor.BLUE -> base.balanced.fill
    LiveColor.OCHRE -> base.performance.fill
    LiveColor.RED -> base.gaming.fill
    LiveColor.PLAIN -> base.ink
    LiveColor.OWN -> Color.hsl(hue.toFloat(), 0.72f, 0.7f).let { if (dark) it else it.darkerThan(0.25f) }
  }
  if (background == LiveBackground.COLOR) {
    val onColor = base.copy(ink = Color.White, ink2 = Color.White.copy(alpha = 0.8f), off = Color.White.copy(alpha = 0.24f), warn = Color(0xFFFFD36B), bad = Color(0xFFFFB4A9))
    return BoardPaint(onColor, Color.White, shade.darkerThan(0.15f).copy(alpha = opacity / 100f), warn, corners.dp)
  }
  return BoardPaint(base, shade, base.page.copy(alpha = opacity / 100f).takeUnless { background == LiveBackground.NONE }, warn, corners.dp)
}

/** Dark enough to stand out from white, or to carry white text. */
private fun Color.darkerThan(luminance: Float): Color {
  var color = this
  while (color.luminance() > luminance) color = lerp(color, Color.Black, 0.06f)
  return color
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
  fun natural(cells: List<LiveCell>, look: LiveLook, paint: BoardPaint, history: List<Float?>): Board =
    Sheet(look, paint, look.size / 100f).board(cells, history, if (look.style == LiveStyle.RINGS) minOf(cells.size, 4) else 2, null)

  /** Fills [room], with everything as large as fits. */
  fun fit(room: Size, cells: List<LiveCell>, look: LiveLook, paint: BoardPaint, history: List<Float?>): Board {
    val columns = when (look.style) {
      LiveStyle.RINGS, LiveStyle.TILES -> 1..cells.size.coerceAtLeast(1)
      // Words below the picture, or beside it.
      LiveStyle.ORBIT, LiveStyle.BLOOM -> 1..2
      else -> 1..1
    }
    val (scale, across) = columns.map { count ->
      val size = Sheet(look, paint, 1f).board(cells, history, count, null).size
      minOf(room.width / size.width, room.height / size.height) to count
    }.maxBy { it.first }
    return Sheet(look, paint, scale.coerceIn(0.3f, 2.4f)).board(cells, history, across, room)
  }

  /** A part of the board. It gets the width that all of them share. */
  private class Part(val width: Float, val height: Float, val draw: DrawScope.(width: Float) -> Unit)

  private inner class Sheet(val look: LiveLook, val paint: BoardPaint, scale: Float) {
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
        LiveStyle.LIST -> rows(cells)
        LiveStyle.DOTS -> cells.map(::dots)
        LiveStyle.RINGS -> cells.chunked(columns.coerceAtLeast(1)).map { rings(it, columns) }
        LiveStyle.CHART -> listOfNotNull(cells.firstOrNull()?.let { chart(it, history) }) + rows(cells.drop(1))
        LiveStyle.BIG -> listOfNotNull(cells.firstOrNull()?.let(::big)) + cells.drop(1).chunked(3).map(::slim)
        LiveStyle.TILES -> cells.chunked(columns.coerceAtLeast(1)).map { tiles(it, columns) }
        LiveStyle.STEMS -> listOf(stems(cells))
        LiveStyle.ORBIT -> cells.take(4).let { shown -> beside(columns, 104.dp.px, legend(shown)) { side -> orbit(shown, side) } }
        LiveStyle.BLOOM -> cells.firstOrNull()?.let { first -> beside(columns, 104.dp.px, listOf(big(first, 30f)) + rows(cells.drop(1))) { side -> flower(first, side) } }.orEmpty()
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
        var y = (size.height - high) / 2
        parts.forEach { part ->
          translate(side, y) { part.draw(this, width) }
          y += part.height + gap
        }
      }
    }

    fun slim(cells: List<LiveCell>): Part {
      val pieces = cells.map { cell -> (if (look.names) label(cell, 11.5f, paint.of(cell.value.level)) else null) to value(cell, 14f) }
      val inner = 4.dp.px
      val between = 11.dp.px
      val widths = pieces.map { (name, value) -> (name?.let { it.size.width + inner } ?: 0f) + value.second }
      val high = pieces.maxOfOrNull { it.second.first.size.height }?.toFloat() ?: 0f
      return Part(widths.sum() + between * (pieces.size - 1).coerceAtLeast(0), high) { width ->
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

    fun rows(cells: List<LiveCell>): List<Part> = cells.map { cell ->
      val name = if (look.names) label(cell, 12.5f) else null
      val (value, width) = value(cell, 14.5f)
      Part((name?.let { it.size.width + 16.dp.px } ?: 0f) + width, value.size.height.toFloat()) { full ->
        if (name != null) drawText(name, topLeft = Offset(0f, value.firstBaseline - name.firstBaseline))
        drawText(value, topLeft = Offset(if (name == null) 0f else full - value.size.width, 0f))
      }
    }

    fun dots(cell: LiveCell): Part {
      val name = if (look.names) label(cell, 12.5f) else null
      val (value, valueWidth) = value(cell, 14f)
      val nameWidth = if (look.names) 34.dp.px.coerceAtLeast(name?.size?.width?.toFloat() ?: 0f) else 0f
      val room = valueWidth.coerceAtLeast(46.dp.px)
      val gap = 8.dp.px
      val start = nameWidth + if (look.names) gap else 0f
      return Part(start + 80.dp.px + gap + room, value.size.height.toFloat()) { full ->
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
      return Part(columns * side + (columns - 1) * between, side + below + if (below > 0) 1.dp.px else 0f) { full ->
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

    /** A square picture with [lines] below it, or beside it with two [columns]. */
    fun beside(columns: Int, side: Float, lines: List<Part>, picture: DrawScope.(side: Float) -> Unit): List<Part> {
      if (columns < 2) return listOf(Part(side, side + 4.dp.px) { full -> translate((full - side) / 2, 0f) { picture(side) } }) + lines
      val gap = 4.dp.px
      val between = 16.dp.px
      val high = lines.sumOf { it.height.toDouble() }.toFloat() + gap * (lines.size - 1).coerceAtLeast(0)
      val height = maxOf(side, high)
      return listOf(Part(side + between + (lines.maxOfOrNull { it.width } ?: 0f), height) { full ->
        translate(0f, (height - side) / 2) { picture(side) }
        var y = (height - high) / 2
        lines.forEach { line ->
          translate(side + between, y) { line.draw(this, full - side - between) }
          y += line.height + gap
        }
      })
    }

    fun big(cell: LiveCell): Part = big(cell, 46f)

    fun big(cell: LiveCell, size: Float): Part {
      val name = if (look.names) label(cell, 13f, paint.of(cell.value.level)) else null
      val (value, width) = value(cell, size, size * 0.42f)
      val above = name?.size?.height?.toFloat() ?: 0f
      return Part(maxOf(width, name?.size?.width?.toFloat() ?: 0f), above + value.size.height) { full ->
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
      return Part(columns * side + (columns - 1) * between, high) { full ->
        val width = (full - (columns - 1) * between) / columns
        shown.forEachIndexed { i, (name, value) ->
          val x = i * (width + between)
          drawRoundRect(off.copy(alpha = off.alpha * 0.45f), Offset(x, 0f), Size(width, high), CornerRadius(minOf(paint.corners.px * 0.6f, high / 2)))
          if (name != null) drawText(name, topLeft = Offset(x + pad, 0.7f * pad))
          drawText(value.first, topLeft = Offset(x + pad, 0.7f * pad + above))
        }
      }
    }

    fun stems(cells: List<LiveCell>): Part {
      val rows = 9
      val pitch = 7.dp.px
      val shown = cells.map { cell -> (if (look.names) label(cell, 11f) else null) to value(cell, 13f, 9f) }
      val side = maxOf(shown.maxOfOrNull { (name, value) -> maxOf(value.second, name?.size?.width?.toFloat() ?: 0f) } ?: 0f, 30.dp.px) + 8.dp.px
      val words = shown.maxOfOrNull { (name, value) -> value.first.size.height + (name?.size?.height ?: 0) } ?: 0
      return Part(side * cells.size, rows * pitch + 3.dp.px + words) { full ->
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
      Part(row.width + dot, row.height) { full ->
        drawCircle(tone(cell, i), 3.5.dp.px, Offset(3.5.dp.px, row.height / 2))
        translate(dot, 0f) { row.draw(this, full - dot) }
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
      val pitch = 6.dp.px
      val rows = 6
      val top = value.size.height + 3.dp.px
      val natural = maxOf(pitch * LiveHistory.LENGTH, valueWidth + (name?.let { it.size.width + 10.dp.px } ?: 0f))
      return Part(natural, top + pitch * rows + 4.dp.px) { full ->
        drawText(value, topLeft = Offset.Zero)
        if (name != null) drawText(name, topLeft = Offset(full - name.size.width, value.firstBaseline - name.firstBaseline))
        val step = full / history.size.coerceAtLeast(1)
        history.forEachIndexed { x, share ->
          repeat(rows) { y ->
            val lit = if (share == null) 0f else (share * rows - y).coerceIn(0f, 1f)
            val color = if (lit <= 0.08f) off else if (x == history.lastIndex) paint.base.heart else paint.of(cell.value.level)
            drawCircle(color, (0.9f + 1.5f * lit).dp.px, Offset((x + 0.5f) * step, top + (rows - y - 0.5f) * pitch))
          }
        }
      }
    }
  }
}
