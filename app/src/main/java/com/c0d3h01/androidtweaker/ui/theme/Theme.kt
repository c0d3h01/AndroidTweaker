package com.c0d3h01.androidtweaker.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile

/** Whether interactions should emit haptic ticks. */
val LocalHaptics = staticCompositionLocalOf { true }

/** The [profile] that runs lends its color to the whole app. */
@Composable
fun AppTheme(settings: AppSettings = AppSettings(), profile: Profile? = null, content: @Composable () -> Unit) {
  val dark = when (settings.theme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  val context = LocalContext.current
  val seeds = if (dark) DarkSeeds else LightSeeds
  var scheme = remember(dark, profile) { seeds.of(profile).let { if (dark) darkScheme(it) else lightScheme(it) } }
  val highContrast = remember(context) { context.contrastLevel() >= 0.5f }
  if (highContrast) scheme = scheme.highContrast()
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
    LocalSeeds provides seeds,
    LocalModeFill provides seeds.of(profile).fill,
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
