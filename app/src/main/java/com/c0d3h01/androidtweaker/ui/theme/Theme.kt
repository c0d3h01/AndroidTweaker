package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.c0d3h01.androidtweaker.domain.pattern.BloomTrait
import com.c0d3h01.androidtweaker.domain.settings.AppSettings
import com.c0d3h01.androidtweaker.domain.settings.ThemeMode
import com.c0d3h01.androidtweaker.domain.tuning.Profile
import com.c0d3h01.androidtweaker.ui.components.sheets.Stage

/** Whether interactions should emit haptic ticks. */
val LocalHaptics = staticCompositionLocalOf { true }

/** What makes the pattern of this phone its own. */
val LocalTrait = staticCompositionLocalOf { BloomTrait.of(BloomTrait.DEFAULT_SEED) }

/** The profile that runs. Flowers that show something other than a profile borrow its pattern. */
val LocalProfile = staticCompositionLocalOf<Profile?> { null }

/** The [profile] that runs lends its color to the whole app. Sheets, menus and questions of [content] open above it. */
@Composable
fun AppTheme(settings: AppSettings = AppSettings(), profile: Profile? = null, content: @Composable () -> Unit) {
  val wanted = when (settings.theme) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }
  CompositionLocalProvider(LocalReduceMotion provides rememberReduceMotion(settings)) { Look(settings, wanted, profile, content) }
}

@Composable
private fun Look(settings: AppSettings, wanted: Boolean, profile: Profile?, content: @Composable () -> Unit) {
  val (dark, reveal) = rememberReveal(wanted)
  var paint = if (dark) DarkPaint else LightPaint
  if (dark && settings.pureBlack) paint = paint.copy(page = Color.Black, soft = Color(0xFF111111), pop = Color(0xFF191919))
  // Second lines take the strongest color, so that every word clears 7:1.
  if (rememberHighContrast()) paint = paint.copy(ink2 = paint.ink, ink3 = paint.ink2, off = paint.ink3)
  val hue = paint.of(profile)
  val fill by animateColorAsState(hue.fill, motionOrSnap(Motion.fade(700)), label = "modeFill")
  val text by animateColorAsState(hue.text, motionOrSnap(Motion.fade(700)), label = "modeText")
  val worn = paint.copy(mode = Hue(fill, text))
  CompositionLocalProvider(
    LocalPaint provides worn,
    LocalProfile provides profile,
    LocalHaptics provides settings.haptics,
    LocalTrait provides remember(settings.patternSeed) { BloomTrait.of(settings.patternSeed) },
  ) {
    MaterialTheme(colorScheme = worn.scheme(), typography = AppTypography) {
      CompositionLocalProvider(LocalContentColor provides worn.ink, LocalTextStyle provides Type.body) {
        Box(reveal.modifier(worn.page)) { Stage(content) }
      }
    }
  }
}
