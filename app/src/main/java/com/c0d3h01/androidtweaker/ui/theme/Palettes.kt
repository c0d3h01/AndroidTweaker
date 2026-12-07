package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.c0d3h01.androidtweaker.domain.settings.ThemePalette

internal fun appPalette(palette: ThemePalette, dark: Boolean): ColorScheme {
  val base = if (dark) BrandDark else BrandLight
  return when (palette) {
    ThemePalette.LIME -> base
    ThemePalette.GLACIER -> if (dark) {
      base.copy(
        primary = Color(0xFF89D8FF), onPrimary = Color(0xFF00354A),
        primaryContainer = Color(0xFF074E69), onPrimaryContainer = Color(0xFFBCEAFF),
        secondary = Color(0xFFAEC8EC), onSecondary = Color(0xFF122F50),
        secondaryContainer = Color(0xFF284665), onSecondaryContainer = Color(0xFFD1E4FF),
        background = Color(0xFF0D141E), surface = Color(0xFF0D141E), surfaceDim = Color(0xFF0D141E),
        onBackground = Color(0xFFE5ECF7), onSurface = Color(0xFFE5ECF7),
        onSurfaceVariant = Color(0xFFB9C9DC), outlineVariant = Color(0xFF37485C),
        surfaceContainerLowest = Color(0xFF090F17), surfaceContainerLow = Color(0xFF151F2C),
        surfaceContainer = Color(0xFF192534), surfaceContainerHigh = Color(0xFF223043),
        surfaceContainerHighest = Color(0xFF2A3A4F), surfaceBright = Color(0xFF35465D),
        inverseSurface = Color(0xFFE0EAF5), inverseOnSurface = Color(0xFF202D3C),
        inversePrimary = Color(0xFF006487), surfaceTint = Color(0xFF89D8FF),
      )
    } else {
      base.copy(
        primary = Color(0xFF006487), onPrimary = Color.White,
        primaryContainer = Color(0xFFBBEAFF), onPrimaryContainer = Color(0xFF001F2D),
        secondary = Color(0xFF365C84), onSecondary = Color.White,
        secondaryContainer = Color(0xFFD1E5FF), onSecondaryContainer = Color(0xFF0B2949),
        background = Color(0xFFF4F9FF), surface = Color(0xFFF4F9FF), surfaceBright = Color(0xFFF4F9FF),
        onBackground = Color(0xFF162330), onSurface = Color(0xFF162330),
        onSurfaceVariant = Color(0xFF42576C), outlineVariant = Color(0xFFC0CFDF),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFECF4FC),
        surfaceContainer = Color(0xFFE4EEF9), surfaceContainerHigh = Color(0xFFDCE8F5),
        surfaceContainerHighest = Color(0xFFD2DFEF), surfaceDim = Color(0xFFD2DEEB),
        inverseSurface = Color(0xFF273543), inverseOnSurface = Color(0xFFE8F0FA),
        inversePrimary = Color(0xFF89D8FF), surfaceTint = Color(0xFF006487),
      )
    }
    ThemePalette.EMBER -> if (dark) {
      base.copy(
        primary = Color(0xFFFFB68C), onPrimary = Color(0xFF4F250A),
        primaryContainer = Color(0xFF6E391C), onPrimaryContainer = Color(0xFFFFDBC7),
        secondary = Color(0xFFF1C38D), onSecondary = Color(0xFF422B0E),
        secondaryContainer = Color(0xFF573B1C), onSecondaryContainer = Color(0xFFFFDEB5),
        background = Color(0xFF19120E), surface = Color(0xFF19120E), surfaceDim = Color(0xFF19120E),
        onBackground = Color(0xFFF5E7DD), onSurface = Color(0xFFF5E7DD),
        onSurfaceVariant = Color(0xFFDCC6B8), outlineVariant = Color(0xFF594337),
        surfaceContainerLowest = Color(0xFF120D0A), surfaceContainerLow = Color(0xFF231A15),
        surfaceContainer = Color(0xFF2B2019), surfaceContainerHigh = Color(0xFF372920),
        surfaceContainerHighest = Color(0xFF45342A), surfaceBright = Color(0xFF4E3A2E),
        inverseSurface = Color(0xFFF1E3DA), inverseOnSurface = Color(0xFF392C24),
        inversePrimary = Color(0xFF934519), surfaceTint = Color(0xFFFFB68C),
      )
    } else {
      base.copy(
        primary = Color(0xFF934519), onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDBC7), onPrimaryContainer = Color(0xFF351300),
        secondary = Color(0xFF794E20), onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFDEB5), onSecondaryContainer = Color(0xFF2A1704),
        background = Color(0xFFFFF8F3), surface = Color(0xFFFFF8F3), surfaceBright = Color(0xFFFFF8F3),
        onBackground = Color(0xFF2C2019), onSurface = Color(0xFF2C2019),
        onSurfaceVariant = Color(0xFF5C493C), outlineVariant = Color(0xFFDAC5B7),
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBF0E9),
        surfaceContainer = Color(0xFFF6E9E0), surfaceContainerHigh = Color(0xFFF1E0D6),
        surfaceContainerHighest = Color(0xFFEBD7CB), surfaceDim = Color(0xFFE6D5CC),
        inverseSurface = Color(0xFF3B2E27), inverseOnSurface = Color(0xFFFFEEE5),
        inversePrimary = Color(0xFFFFB68C), surfaceTint = Color(0xFF934519),
      )
    }
  }
}
