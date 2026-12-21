package com.c0d3h01.androidtweaker.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Spring tokens that mirror Material 3 Expressive's motion scheme.
 *
 * Composables should prefer `MaterialTheme.motionScheme`. These copies exist for the
 * places that run outside composition (navigation and AnimatedContent transition
 * lambdas), so every animation in the app still shares one set of physics.
 *
 * Spatial specs move things (position, size, scale, shape) and may overshoot.
 * Effects specs change color and opacity and are critically damped, so alpha never
 * bounces past its target.
 */
object Motion {
  // Spatial: small components (switches, buttons, chips).
  fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)

  // Spatial: partial-screen elements (cards, sheets, indicators).
  fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)

  // Spatial: full-screen transitions.
  fun <T> spatialSlow(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 200f)

  // Press feedback: a quick, slightly bouncy squish.
  fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)

  // Effects: color and opacity, never overshoot.
  fun <T> effectsFast(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
  fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
  fun <T> effectsSlow(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 800f)

  // Instruments: a weighty needle that settles calmly on live readings.
  fun <T> gauge(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = 60f)

  val offset: SpringSpec<IntOffset> = spring(dampingRatio = 0.8f, stiffness = 380f)
  val offsetSlow: SpringSpec<IntOffset> = spring(dampingRatio = 0.8f, stiffness = 200f)
  val size: SpringSpec<IntSize> = spring(dampingRatio = 0.8f, stiffness = 380f)
}

/** True when the system "Remove animations" setting is on. */
val LocalReduceMotion = staticCompositionLocalOf { false }

@Composable
internal fun rememberReduceMotion(): Boolean {
  val resolver = LocalContext.current.contentResolver
  return remember(resolver) {
    runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
  }
}

/** Expressive springs normally; the calmer standard scheme when animations are reduced. */
internal fun appMotionScheme(reduce: Boolean): MotionScheme =
  if (reduce) MotionScheme.standard() else MotionScheme.expressive()

/** Picks [spec] unless the user removed animations, in which case values jump. */
@Composable
@ReadOnlyComposable
fun <T> motionOrSnap(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
  if (LocalReduceMotion.current) snap() else spec
