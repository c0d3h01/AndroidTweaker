package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.c0d3h01.androidtweaker.domain.tuning.Profile

/** One hue: [fill] for seeds and other shapes, [text] for words, icons and buttons, where it needs more contrast. */
@Immutable
data class Hue(val fill: Color, val text: Color)

/**
 * Every color of the app. Teal, blue, ochre and yellow are plate 247 of Sanzo Wada's
 * "A Dictionary of Color Combinations"; the red is from plate 241. The profile that runs lends
 * its hue to everything that can be pressed.
 */
@Immutable
data class Paint(
  val dark: Boolean,
  val page: Color,
  val ink: Color,
  /** Second lines and values. */
  val ink2: Color,
  /** Arrows and resting icons. */
  val ink3: Color,
  /** A seed that is not lit. */
  val off: Color,
  /** Fields that take text. */
  val soft: Color,
  /** Menus and questions, which float above the page. */
  val pop: Color,
  val battery: Hue,
  val balanced: Hue,
  val performance: Hue,
  val gaming: Hue,
  /** The seeds of a pattern that is not in use. */
  val resting: Color,
  val warn: Color,
  val bad: Color,
  /** The hue of the profile that runs. */
  val mode: Hue,
) {
  val heart: Color get() = Color(0xFFFFDD00)

  /** The background of a word or a row that can be pressed. */
  val tint: Color get() = mode.fill.copy(alpha = if (dark) 0.17f else 0.10f).compositeOver(page)

  /** The background of a switch that is on, with white words on it. */
  val solid: Color get() = if (dark) mode.fill.copy(alpha = 0.5f).compositeOver(page) else mode.text

  /** On a button in [mode]'s text color, or on [ink]. */
  val onInk: Color get() = if (dark) Color(0xFF101415) else Color.White

  /** Without a profile the app wears the color of Balanced. */
  fun of(profile: Profile?): Hue = when (profile) {
    Profile.BATTERY -> battery
    Profile.PERFORMANCE -> performance
    Profile.GAMING -> gaming
    Profile.BALANCED, null -> balanced
  }
}

private val Snow = Color(0xFFF2F5F6)
private val Ink = Color(0xFF12181C)
private val BlueOnPaper = Hue(Color(0xFF1D3C7F), Color(0xFF1D3C7F))
private val BlueAtNight = Hue(Color(0xFF7D9FEF), Color(0xFF9DB7F5))

internal val LightPaint = Paint(
  dark = false,
  page = Color.White, ink = Ink, ink2 = Color(0xFF566067), ink3 = Color(0xFFAAB3B9),
  off = Color(0xFFD5DBDF), soft = Color(0xFFF2F4F5), pop = Color.White,
  battery = Hue(Color(0xFF008C84), Color(0xFF00716A)),
  balanced = BlueOnPaper,
  performance = Hue(Color(0xFFC07015), Color(0xFF94530A)),
  gaming = Hue(Color(0xFFD83518), Color(0xFFB92A10)),
  resting = Color(0xFFA9B2B8), warn = Color(0xFF94530A), bad = Color(0xFFB92A10), mode = BlueOnPaper,
)

internal val DarkPaint = Paint(
  dark = true,
  page = Color(0xFF101415), ink = Snow, ink2 = Color(0xFFA3ADB2), ink3 = Color(0xFF5E696F),
  off = Color(0xFF343C41), soft = Color(0xFF1A2022), pop = Color(0xFF20272A),
  battery = Hue(Color(0xFF35B5AB), Color(0xFF56C9C0)),
  balanced = BlueAtNight,
  performance = Hue(Color(0xFFE39A45), Color(0xFFECAE66)),
  gaming = Hue(Color(0xFFF4745A), Color(0xFFFF8D75)),
  resting = Color(0xFF6D787E), warn = Color(0xFFEBA958), bad = Color(0xFFFF8A70), mode = BlueAtNight,
)

/** What a sheet that covers the page is painted with. */
internal fun Paint.onSheet() = if (dark && page != Color.Black) copy(page = Color(0xFF181E20), soft = Color(0xFF242C2F)) else this

val LocalPaint = compositionLocalOf { LightPaint }

/** For the few parts that still come from Material, such as the selection of text. */
internal fun Paint.scheme(): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
  primary = mode.text, onPrimary = onInk, primaryContainer = tint, onPrimaryContainer = mode.text,
  secondary = mode.text, onSecondary = onInk, secondaryContainer = tint, onSecondaryContainer = mode.text,
  error = bad, onError = onInk,
  background = page, onBackground = ink, surface = page, onSurface = ink,
  surfaceVariant = soft, onSurfaceVariant = ink2, outline = ink3, outlineVariant = off, surfaceTint = page,
  surfaceContainerLowest = page, surfaceContainerLow = soft, surfaceContainer = soft,
  surfaceContainerHigh = pop, surfaceContainerHighest = pop, inverseSurface = ink, inverseOnSurface = page,
)
