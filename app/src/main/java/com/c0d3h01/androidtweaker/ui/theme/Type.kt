package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R

val Inter = FontFamily(
  Font(R.font.inter, FontWeight.Normal),
  Font(R.font.inter, FontWeight.Medium),
  Font(R.font.inter, FontWeight.SemiBold),
  Font(R.font.inter, FontWeight.Bold),
)

/** Tabular figures for live readouts so digits never jitter. */
val Mono = FontFamily(
  Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
  Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
  Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
)

private val base = Typography().let {
  it.copy(
    titleMedium = it.titleMedium.copy(fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    bodyMedium = it.bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = it.bodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.sp),
    labelLarge = it.labelLarge.copy(letterSpacing = 0.sp),
  )
}

private fun TextStyle.inter(weight: FontWeight, tracking: Float? = null) =
  copy(fontFamily = Inter, fontWeight = weight, letterSpacing = tracking?.sp ?: letterSpacing)

/**
 * Material 3 Expressive type scale: 15 baseline styles for running text and 15
 * emphasized styles (one weight step heavier, tighter tracking) for editorial
 * moments such as hero numbers, screen titles and calls to action.
 */
val AppTypography = Typography(
  displayLarge = base.displayLarge.inter(FontWeight.Medium, -1.5f),
  displayMedium = base.displayMedium.inter(FontWeight.Medium, -1f),
  displaySmall = base.displaySmall.inter(FontWeight.Medium, -0.5f),
  headlineLarge = base.headlineLarge.inter(FontWeight.Medium, -0.5f),
  headlineMedium = base.headlineMedium.inter(FontWeight.Medium, -0.25f),
  headlineSmall = base.headlineSmall.inter(FontWeight.Medium),
  titleLarge = base.titleLarge.inter(FontWeight.SemiBold, -0.4f),
  titleMedium = base.titleMedium.inter(FontWeight.Medium),
  titleSmall = base.titleSmall.inter(FontWeight.Medium),
  bodyLarge = base.bodyLarge.inter(FontWeight.Normal),
  bodyMedium = base.bodyMedium.inter(FontWeight.Normal),
  bodySmall = base.bodySmall.inter(FontWeight.Normal),
  labelLarge = base.labelLarge.inter(FontWeight.Medium),
  labelMedium = base.labelMedium.inter(FontWeight.Medium),
  labelSmall = base.labelSmall.inter(FontWeight.Medium, 0.6f),
  displayLargeEmphasized = base.displayLarge.inter(FontWeight.Bold, -2f),
  displayMediumEmphasized = base.displayMedium.inter(FontWeight.Bold, -1.5f),
  displaySmallEmphasized = base.displaySmall.inter(FontWeight.Bold, -1f),
  headlineLargeEmphasized = base.headlineLarge.inter(FontWeight.Bold, -0.75f),
  headlineMediumEmphasized = base.headlineMedium.inter(FontWeight.Bold, -0.5f),
  headlineSmallEmphasized = base.headlineSmall.inter(FontWeight.SemiBold, -0.25f),
  titleLargeEmphasized = base.titleLarge.inter(FontWeight.SemiBold, -0.2f),
  titleMediumEmphasized = base.titleMedium.inter(FontWeight.SemiBold),
  titleSmallEmphasized = base.titleSmall.inter(FontWeight.SemiBold),
  bodyLargeEmphasized = base.bodyLarge.inter(FontWeight.Medium),
  bodyMediumEmphasized = base.bodyMedium.inter(FontWeight.Medium),
  bodySmallEmphasized = base.bodySmall.inter(FontWeight.Medium),
  labelLargeEmphasized = base.labelLarge.inter(FontWeight.SemiBold),
  labelMediumEmphasized = base.labelMedium.inter(FontWeight.SemiBold),
  labelSmallEmphasized = base.labelSmall.inter(FontWeight.SemiBold, 0.6f),
)

/**
 * Numbers use Inter's tabular figures so live values never jitter. The mono face
 * is reserved for raw logs and kernel values.
 */
object Readout {
  private const val TABULAR = "tnum, ss01"
  val hero = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1.6).sp, fontFeatureSettings = TABULAR)
  val large = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, fontFeatureSettings = TABULAR)
  val tile = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = TABULAR)
  val medium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = TABULAR)
  val small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 14.sp, fontFeatureSettings = TABULAR)
  val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp)
}
