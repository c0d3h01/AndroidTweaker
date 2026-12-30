package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.c0d3h01.androidtweaker.domain.tuning.Profile

/** One hue: [fill] for seeds and other shapes, [text] for words, icons and buttons, where it needs more contrast. */
@Immutable
data class Hue(val fill: Color, val text: Color)

/**
 * The colors of the seeds. Teal, blue, ochre and yellow are plate 247 of Sanzo Wada's
 * "A Dictionary of Color Combinations"; the red is from plate 241.
 */
@Immutable
data class SeedColors(
  val battery: Hue,
  val balanced: Hue,
  val performance: Hue,
  val gaming: Hue,
  val heart: Color,
  /** A seed that is not lit. */
  val off: Color,
  /** The seeds of a pattern that is not in use. */
  val resting: Color,
) {
  /** Without a profile the app wears the color of Balanced. */
  fun of(profile: Profile?): Hue = when (profile) {
    Profile.BATTERY -> battery
    Profile.PERFORMANCE -> performance
    Profile.GAMING -> gaming
    Profile.BALANCED, null -> balanced
  }
}

internal val LightSeeds = SeedColors(
  battery = Hue(Color(0xFF008C84), Color(0xFF00716A)),
  balanced = Hue(Color(0xFF1D3C7F), Color(0xFF1D3C7F)),
  performance = Hue(Color(0xFFC07015), Color(0xFF94530A)),
  gaming = Hue(Color(0xFFD83518), Color(0xFFB92A10)),
  heart = Color(0xFFFFDD00), off = Color(0xFFD5DBDF), resting = Color(0xFFA9B2B8),
)
internal val DarkSeeds = SeedColors(
  battery = Hue(Color(0xFF35B5AB), Color(0xFF56C9C0)),
  balanced = Hue(Color(0xFF7D9FEF), Color(0xFF9DB7F5)),
  performance = Hue(Color(0xFFE39A45), Color(0xFFECAE66)),
  gaming = Hue(Color(0xFFF4745A), Color(0xFFFF8D75)),
  heart = Color(0xFFFFDD00), off = Color(0xFF343C41), resting = Color(0xFF6D787E),
)

val LocalSeeds = staticCompositionLocalOf { LightSeeds }

/** The fill of the profile in use, for shapes. Words and buttons use the primary color. */
val LocalModeFill = staticCompositionLocalOf { LightSeeds.balanced.fill }

private val Paper = Color.White
private val Ink = Color(0xFF12181C)
private val Night = Color(0xFF101415)
private val Snow = Color(0xFFF2F5F6)

/** Paper or night, with the [hue] of the profile in use for everything that can be pressed. */
internal fun lightScheme(hue: Hue): ColorScheme {
  val tint = hue.fill.copy(alpha = 0.10f).compositeOver(Paper)
  return lightColorScheme(
    primary = hue.text, onPrimary = Paper, primaryContainer = tint, onPrimaryContainer = hue.text,
    secondary = hue.text, onSecondary = Paper, secondaryContainer = tint, onSecondaryContainer = hue.text,
    tertiary = Color(0xFF94530A), onTertiary = Paper, tertiaryContainer = Color(0xFFF9F1E8), onTertiaryContainer = Color(0xFF94530A),
    error = Color(0xFFB92A10), onError = Paper, errorContainer = Color(0xFFF7E8E5), onErrorContainer = Color(0xFFB92A10),
    background = Paper, onBackground = Ink, surface = Paper, onSurface = Ink,
    surfaceVariant = Color(0xFFE9EDEF), onSurfaceVariant = Color(0xFF566067),
    outline = Color(0xFF7D878D), outlineVariant = Color(0xFFD5DBDF), surfaceTint = Paper,
    surfaceContainerLowest = Paper, surfaceContainerLow = Color(0xFFF8F9FA), surfaceContainer = Color(0xFFF2F4F5),
    surfaceContainerHigh = Color(0xFFEBEEF0), surfaceContainerHighest = Color(0xFFDFE4E7),
    surfaceBright = Paper, surfaceDim = Color(0xFFDFE4E7),
    inverseSurface = Ink, inverseOnSurface = Snow, inversePrimary = DarkSeeds.heart,
  )
}

internal fun darkScheme(hue: Hue): ColorScheme {
  val tint = hue.fill.copy(alpha = 0.17f).compositeOver(Night)
  return darkColorScheme(
    primary = hue.text, onPrimary = Night, primaryContainer = tint, onPrimaryContainer = hue.text,
    secondary = hue.text, onSecondary = Night, secondaryContainer = tint, onSecondaryContainer = hue.text,
    tertiary = Color(0xFFEBA958), onTertiary = Night, tertiaryContainer = Color(0xFF352B20), onTertiaryContainer = Color(0xFFEBA958),
    error = Color(0xFFFF8A70), onError = Night, errorContainer = Color(0xFF39282A), onErrorContainer = Color(0xFFFF8A70),
    background = Night, onBackground = Snow, surface = Night, onSurface = Snow,
    surfaceVariant = Color(0xFF283034), onSurfaceVariant = Color(0xFFA3ADB2),
    outline = Color(0xFF7A858B), outlineVariant = Color(0xFF343C41), surfaceTint = Night,
    surfaceContainerLowest = Color(0xFF0B0E0F), surfaceContainerLow = Color(0xFF181E20), surfaceContainer = Color(0xFF1A2022),
    surfaceContainerHigh = Color(0xFF20272A), surfaceContainerHighest = Color(0xFF2D363A),
    surfaceBright = Color(0xFF343C41), surfaceDim = Night,
    inverseSurface = Snow, inverseOnSurface = Ink, inversePrimary = LightSeeds.balanced.text,
  )
}

/** What a reading means, whatever profile runs. */
@Immutable
data class SignalColors(
  val good: Color,
  val warn: Color,
  val bad: Color,
  val info: Color,
)

internal val DarkSignals = SignalColors(good = DarkSeeds.battery.text, warn = Color(0xFFEBA958), bad = Color(0xFFFF8A70), info = DarkSeeds.balanced.text)
internal val LightSignals = SignalColors(good = LightSeeds.battery.text, warn = Color(0xFF94530A), bad = Color(0xFFB92A10), info = LightSeeds.balanced.text)

val LocalSignals = staticCompositionLocalOf { DarkSignals }
