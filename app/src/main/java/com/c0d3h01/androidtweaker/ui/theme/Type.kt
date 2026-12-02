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

private val base = Typography()

val AppTypography = Typography(
  displayLarge = base.displayLarge.copy(fontFamily = Inter, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp),
  displayMedium = base.displayMedium.copy(fontFamily = Inter, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
  displaySmall = base.displaySmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
  headlineLarge = base.headlineLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
  headlineMedium = base.headlineMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
  headlineSmall = base.headlineSmall.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
  titleLarge = base.titleLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
  titleMedium = base.titleMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
  titleSmall = base.titleSmall.copy(fontFamily = Inter, fontWeight = FontWeight.Medium),
  bodyLarge = base.bodyLarge.copy(fontFamily = Inter),
  bodyMedium = base.bodyMedium.copy(fontFamily = Inter),
  bodySmall = base.bodySmall.copy(fontFamily = Inter),
  labelLarge = base.labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
  labelMedium = base.labelMedium.copy(fontFamily = Inter, fontWeight = FontWeight.Medium),
  labelSmall = base.labelSmall.copy(fontFamily = Inter, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
)

/**
 * Numbers use Inter's tabular figures so live values never jitter. The mono face
 * is reserved for the hero dial (the instrument) and for raw logs.
 */
object Readout {
  private const val TABULAR = "tnum, ss01"
  val hero = TextStyle(fontFamily = Mono, fontWeight = FontWeight.SemiBold, fontSize = 64.sp, letterSpacing = (-3).sp)
  val large = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, letterSpacing = (-0.8).sp, fontFeatureSettings = TABULAR)
  val medium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = TABULAR)
  val small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 14.sp, fontFeatureSettings = TABULAR)
  val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp)
}
