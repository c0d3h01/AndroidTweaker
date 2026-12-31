package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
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

/** Figures all have the same width, so a live value never shakes. [line] is a share of [size]. */
private fun figtree(size: Float, weight: Int, tracking: Float = -0.008f, line: Float = 1.38f) = TextStyle(
  fontFamily = Figtree, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = (size * line).sp,
  letterSpacing = tracking.em, fontFeatureSettings = "tnum",
  lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Breaks lines so that no word is left alone on the last one. */
private fun TextStyle.even() = copy(lineBreak = LineBreak.Paragraph)

object Type {
  /** The battery level, the largest thing on a page. */
  val level = figtree(92f, 800, -0.065f, 0.86f)
  val pageTitle = figtree(38f, 800, -0.035f, 1.08f).copy(lineBreak = LineBreak.Heading)
  val sheetTitle = figtree(27f, 800, -0.03f, 1.15f)
  val name = figtree(26f, 800, -0.03f, 1.2f)
  val figure = figtree(23f, 800, -0.025f, 1.3f)
  val section = figtree(20f, 800, -0.025f, 1.2f)
  /** A setting that reads as a sentence, and its smaller form. */
  val sentence = figtree(23f, 600, -0.022f, 1.3f)
  val smallSentence = figtree(19f, 600, -0.018f, 1.3f)
  val body = figtree(17f, 500).even()
  val row = figtree(17f, 600, line = 1.3f)
  val strong = figtree(17f, 700, line = 1.3f)
  val button = figtree(18f, 700, line = 1.3f)
  val action = figtree(16f, 700, line = 1.3f)
  val value = figtree(15.5f, 500)
  val second = figtree(14.5f, 500, line = 1.35f).even()
  val label = figtree(14f, 500, line = 1.42f).even()
  val tab = figtree(13f, 600, line = 1.3f)
  val code = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 12.5.sp, lineHeight = 19.4.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
}

internal val AppTypography = Typography(bodyLarge = Type.body, bodyMedium = Type.value, labelLarge = Type.action)

/** The style, growing with the font size of the system only up to [scale]. For large words that would break, and labels with little room. */
@Composable
@ReadOnlyComposable
internal fun TextStyle.upTo(scale: Float): TextStyle {
  val limit = minOf(1f, scale / LocalDensity.current.fontScale)
  return if (limit == 1f) this else copy(fontSize = fontSize * limit, lineHeight = lineHeight * limit)
}
