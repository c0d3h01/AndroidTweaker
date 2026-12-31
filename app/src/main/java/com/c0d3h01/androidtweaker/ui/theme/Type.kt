package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R

/** Four weights. Text that asks for Normal gets Medium, the lightest one. */
val Figtree = FontFamily(
  Font(R.font.figtree_medium, FontWeight.Medium),
  Font(R.font.figtree_semibold, FontWeight.SemiBold),
  Font(R.font.figtree_bold, FontWeight.Bold),
  Font(R.font.figtree_extrabold, FontWeight.ExtraBold),
)

/** Raw logs and kernel values. */
val Mono = FontFamily(
  Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
  Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
  Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
)

private val base = Typography().let {
  it.copy(
    titleMedium = it.titleMedium.copy(fontSize = 16.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
    bodyMedium = it.bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = it.bodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.sp),
    labelLarge = it.labelLarge.copy(letterSpacing = 0.sp),
  )
}

private fun TextStyle.figtree(weight: FontWeight, tracking: Float? = null) =
  copy(fontFamily = Figtree, fontWeight = weight, letterSpacing = tracking?.sp ?: letterSpacing)

/**
 * Material 3 Expressive type scale: 15 baseline styles for running text and 15
 * emphasized styles (one weight step heavier, tighter tracking) for editorial
 * moments such as hero numbers, screen titles and calls to action.
 */
val AppTypography = Typography(
  displayLarge = base.displayLarge.figtree(FontWeight.Bold, -1.5f),
  displayMedium = base.displayMedium.figtree(FontWeight.Bold, -1f),
  displaySmall = base.displaySmall.figtree(FontWeight.Bold, -0.5f),
  headlineLarge = base.headlineLarge.figtree(FontWeight.Bold, -0.5f),
  headlineMedium = base.headlineMedium.figtree(FontWeight.Bold, -0.25f),
  headlineSmall = base.headlineSmall.figtree(FontWeight.Bold),
  titleLarge = base.titleLarge.figtree(FontWeight.Bold, -0.4f),
  titleMedium = base.titleMedium.figtree(FontWeight.SemiBold),
  titleSmall = base.titleSmall.figtree(FontWeight.Medium),
  bodyLarge = base.bodyLarge.figtree(FontWeight.Medium),
  bodyMedium = base.bodyMedium.figtree(FontWeight.Medium),
  bodySmall = base.bodySmall.figtree(FontWeight.Medium),
  labelLarge = base.labelLarge.figtree(FontWeight.Medium),
  labelMedium = base.labelMedium.figtree(FontWeight.Medium),
  labelSmall = base.labelSmall.figtree(FontWeight.Medium, 0.6f),
  displayLargeEmphasized = base.displayLarge.figtree(FontWeight.ExtraBold, -2f),
  displayMediumEmphasized = base.displayMedium.figtree(FontWeight.Bold, -1.5f),
  displaySmallEmphasized = base.displaySmall.figtree(FontWeight.Bold, -1f),
  headlineLargeEmphasized = base.headlineLarge.figtree(FontWeight.ExtraBold, -1f),
  headlineMediumEmphasized = base.headlineMedium.figtree(FontWeight.Bold, -0.5f),
  headlineSmallEmphasized = base.headlineSmall.figtree(FontWeight.SemiBold, -0.25f),
  titleLargeEmphasized = base.titleLarge.figtree(FontWeight.ExtraBold, -0.2f),
  titleMediumEmphasized = base.titleMedium.figtree(FontWeight.Bold),
  titleSmallEmphasized = base.titleSmall.figtree(FontWeight.SemiBold),
  bodyLargeEmphasized = base.bodyLarge.figtree(FontWeight.SemiBold),
  bodyMediumEmphasized = base.bodyMedium.figtree(FontWeight.SemiBold),
  bodySmallEmphasized = base.bodySmall.figtree(FontWeight.SemiBold),
  labelLargeEmphasized = base.labelLarge.figtree(FontWeight.SemiBold),
  labelMediumEmphasized = base.labelMedium.figtree(FontWeight.SemiBold),
  labelSmallEmphasized = base.labelSmall.figtree(FontWeight.SemiBold, 0.6f),
)

/**
 * Numbers use tabular figures so live values never jitter. The mono face is
 * reserved for raw logs and kernel values.
 */
object Readout {
  private const val TABULAR = "tnum"
  val hero = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, lineHeight = 46.sp, letterSpacing = (-1.6).sp, fontFeatureSettings = TABULAR)
  val large = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp, fontFeatureSettings = TABULAR)
  val tile = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = TABULAR)
  val medium = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = (-0.3).sp, fontFeatureSettings = TABULAR)
  val small = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.Medium, fontSize = 14.sp, fontFeatureSettings = TABULAR)
  /** Settings and states that read as a sentence. */
  val sentence = TextStyle(fontFamily = Figtree, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp)
  val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp)
}
