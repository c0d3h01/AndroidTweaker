package com.c0d3h01.androidtweaker.ui.live

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.live.LiveBackground
import com.c0d3h01.androidtweaker.domain.live.LiveColor
import com.c0d3h01.androidtweaker.domain.live.LiveLevel
import com.c0d3h01.androidtweaker.domain.live.LiveLook
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.theme.DarkPaint
import com.c0d3h01.androidtweaker.ui.theme.LightPaint
import com.c0d3h01.androidtweaker.ui.theme.Paint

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
  // A widget in the color follows the phone, so that it has the blue that is on its page.
  val hues = if (background == LiveBackground.COLOR && !night) LightPaint else base
  val shade = when (color) {
    LiveColor.MODE -> hues.of(profile).fill
    LiveColor.TEAL -> hues.battery.fill
    LiveColor.BLUE -> hues.balanced.fill
    LiveColor.OCHRE -> hues.performance.fill
    LiveColor.RED -> hues.gaming.fill
    LiveColor.PLAIN -> base.ink
    LiveColor.OWN -> Color.hsl(hue.toFloat(), 0.72f, 0.7f).let { if (dark) it else it.darkerThan(0.25f) }
  }
  val seeds = base.copy(off = if (dark) Color.White.copy(alpha = 0.19f) else base.ink.copy(alpha = 0.15f))
  if (background == LiveBackground.COLOR) {
    val onColor = seeds.copy(warn = Color(0xFFFFD36B), bad = Color(0xFFFFB4A9))
    // Seeds in the color itself would not show on it.
    return BoardPaint(onColor, lerp(shade, Color.White, 0.45f), lerp(shade, Color(0xFF10141A), 0.28f).darkerThan(0.2f).copy(alpha = opacity / 100f), warn, corners.dp)
  }
  return BoardPaint(seeds, shade, base.page.copy(alpha = opacity / 100f).takeUnless { background == LiveBackground.NONE }, warn, corners.dp)
}

/** Dark enough to stand out from white, or to carry white text. */
private fun Color.darkerThan(luminance: Float): Color {
  var color = this
  while (color.luminance() > luminance) color = lerp(color, Color.Black, 0.06f)
  return color
}
