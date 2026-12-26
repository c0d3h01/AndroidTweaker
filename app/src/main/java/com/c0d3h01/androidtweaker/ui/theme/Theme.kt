package com.c0d3h01.androidtweaker.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.BarEffect
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode

/**
 * Corner scale. Chips and buttons are pills, list segments and tiles sit at
 * medium, cards at large and hero surfaces and sheets at extra large, so
 * containers read as nested rather than uniform.
 */
val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(26.dp),
  extraLarge = RoundedCornerShape(34.dp),
)

/** Shapes outside the standard scale. */
object AppShape {
  /** Hero cards: the one element per screen that carries the screen's story. */
  val hero = RoundedCornerShape(40.dp)

  /** Inner corners of a segmented list; the group's outer corners stay large. */
  val segment = RoundedCornerShape(6.dp)
}

/** Whether interactions should emit haptic ticks. */
val LocalHaptics = staticCompositionLocalOf { true }
val LocalBarEffect = staticCompositionLocalOf { BarEffect.CLEAR }

@Composable
fun AppTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
  val dark = when (settings.theme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val context = LocalContext.current
  val dynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  // Reads dozens of system colors. A new wallpaper restarts the activity, and with it this.
  val base = remember(context, dynamic, dark, settings.palette) {
    when {
      dynamic -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
      else -> appPalette(settings.palette, dark)
    }
  }
  var scheme = base
  // Wallpaper colors already follow the system contrast level; brand palettes adapt here.
  val highContrast = remember(context) { context.contrastLevel() >= 0.5f }
  if (highContrast && !dynamic) scheme = scheme.highContrast()
  if (dark && settings.pureBlack) {
    scheme = scheme.copy(
      background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
      surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0A0A),
      surfaceContainer = Color(0xFF111111), surfaceContainerHigh = Color(0xFF191919),
      surfaceContainerHighest = Color(0xFF222222),
    )
  }
  val reduceMotion = rememberReduceMotion()
  CompositionLocalProvider(
    LocalSignals provides if (dark) DarkSignals else LightSignals,
    LocalHaptics provides settings.haptics,
    LocalBarEffect provides settings.barEffect,
    LocalReduceMotion provides reduceMotion,
  ) {
    MaterialExpressiveTheme(
      colorScheme = scheme,
      motionScheme = appMotionScheme(reduceMotion),
      shapes = AppShapes,
      typography = AppTypography,
      content = content,
    )
  }
}

/** Android 14's contrast slider: 0 is standard, 0.5 medium and 1 high. */
private fun Context.contrastLevel(): Float =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    (getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.contrast ?: 0f
  } else {
    0f
  }

/** Secondary text and outlines take the strongest foreground so every pairing clears 7:1. */
private fun ColorScheme.highContrast(): ColorScheme = copy(
  onSurfaceVariant = onSurface,
  outline = onSurface,
  outlineVariant = onSurfaceVariant,
)

object Spacing {
  val gutter = 16.dp
  val section = 24.dp
  val item = 12.dp
}
