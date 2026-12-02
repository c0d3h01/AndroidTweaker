package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand: the tuner-dial lime on graphite.
private val Lime = Color(0xFFBFFF3C)
private val LimeDeep = Color(0xFF4A6800)
private val Graphite = Color(0xFF0D110C)

internal val BrandDark = darkColorScheme(
  primary = Lime,
  onPrimary = Color(0xFF213600),
  primaryContainer = Color(0xFF344E00),
  onPrimaryContainer = Color(0xFFD5FF8F),
  secondary = Color(0xFF8FD9C3),
  onSecondary = Color(0xFF00382D),
  secondaryContainer = Color(0xFF0F5143),
  onSecondaryContainer = Color(0xFFABF5DE),
  tertiary = Color(0xFFFFB870),
  onTertiary = Color(0xFF4A2800),
  tertiaryContainer = Color(0xFF693C00),
  onTertiaryContainer = Color(0xFFFFDCBE),
  error = Color(0xFFFFB4AB),
  onError = Color(0xFF690005),
  errorContainer = Color(0xFF93000A),
  onErrorContainer = Color(0xFFFFDAD6),
  background = Graphite,
  onBackground = Color(0xFFE2E4D9),
  surface = Graphite,
  onSurface = Color(0xFFE2E4D9),
  surfaceVariant = Color(0xFF44483D),
  onSurfaceVariant = Color(0xFFC4C8B9),
  outline = Color(0xFF8E9284),
  outlineVariant = Color(0xFF44483D),
  surfaceContainerLowest = Color(0xFF080B07),
  surfaceContainerLow = Color(0xFF151A13),
  surfaceContainer = Color(0xFF1A1F17),
  surfaceContainerHigh = Color(0xFF242A21),
  surfaceContainerHighest = Color(0xFF2F352B),
  surfaceBright = Color(0xFF343B30),
  surfaceDim = Graphite,
  inverseSurface = Color(0xFFE2E4D9),
  inverseOnSurface = Color(0xFF2E322A),
  inversePrimary = LimeDeep,
)

internal val BrandLight = lightColorScheme(
  primary = LimeDeep,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFC4F27A),
  onPrimaryContainer = Color(0xFF131F00),
  secondary = Color(0xFF1F6B59),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFABF5DE),
  onSecondaryContainer = Color(0xFF00201A),
  tertiary = Color(0xFF8A5100),
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFFDCBE),
  onTertiaryContainer = Color(0xFF2C1600),
  error = Color(0xFFBA1A1A),
  onError = Color.White,
  errorContainer = Color(0xFFFFDAD6),
  onErrorContainer = Color(0xFF410002),
  background = Color(0xFFF7F9F2),
  onBackground = Color(0xFF1A1C16),
  surface = Color(0xFFF7F9F2),
  onSurface = Color(0xFF1A1C16),
  surfaceVariant = Color(0xFFE1E4D5),
  onSurfaceVariant = Color(0xFF44483D),
  outline = Color(0xFF75796C),
  outlineVariant = Color(0xFFC4C8B9),
  surfaceContainerLowest = Color.White,
  surfaceContainerLow = Color(0xFFF1F4EB),
  surfaceContainer = Color(0xFFEBEEE5),
  surfaceContainerHigh = Color(0xFFE6E9DF),
  surfaceContainerHighest = Color(0xFFE0E3DA),
  surfaceBright = Color(0xFFF7F9F2),
  surfaceDim = Color(0xFFD8DBD2),
  inverseSurface = Color(0xFF2F312A),
  inverseOnSurface = Color(0xFFF0F2E8),
  inversePrimary = Lime,
)

/** Semantic signal colors for instruments, tuned per theme for contrast. */
@Immutable
data class SignalColors(
  val good: Color,
  val warn: Color,
  val bad: Color,
  val info: Color,
  val charge: Color,
)

internal val DarkSignals = SignalColors(
  good = Color(0xFF7BE38E), warn = Color(0xFFFFC56B), bad = Color(0xFFFF8A80), info = Color(0xFF7CC8FF), charge = Lime,
)
internal val LightSignals = SignalColors(
  good = Color(0xFF1C7A33), warn = Color(0xFF9A5B00), bad = Color(0xFFC62828), info = Color(0xFF0B63A8), charge = LimeDeep,
)

val LocalSignals = staticCompositionLocalOf { DarkSignals }
