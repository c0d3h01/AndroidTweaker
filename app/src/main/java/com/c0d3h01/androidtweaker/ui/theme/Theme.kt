package com.c0d3h01.androidtweaker.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.BarEffect
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode

val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(28.dp),
  extraLarge = RoundedCornerShape(36.dp),
)

/** Whether interactions should emit haptic ticks. */
val LocalHaptics = staticCompositionLocalOf { true }
val LocalBarEffect = staticCompositionLocalOf { BarEffect.FROSTED }

@Composable
fun AppTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
  val dark = when (settings.theme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val context = LocalContext.current
  var scheme = when {
    settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
      if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    else -> appPalette(settings.palette, dark)
  }
  if (dark && settings.pureBlack) {
    scheme = scheme.copy(
      background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
      surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0A0A),
      surfaceContainer = Color(0xFF111111), surfaceContainerHigh = Color(0xFF191919),
      surfaceContainerHighest = Color(0xFF222222),
    )
  }
  CompositionLocalProvider(
    LocalSignals provides if (dark) DarkSignals else LightSignals,
    LocalHaptics provides settings.haptics,
    LocalBarEffect provides settings.barEffect,
  ) {
    MaterialTheme(colorScheme = scheme, typography = AppTypography, shapes = AppShapes, content = content)
  }
}

object Spacing {
  val gutter = 16.dp
  val section = 24.dp
  val item = 12.dp
}
