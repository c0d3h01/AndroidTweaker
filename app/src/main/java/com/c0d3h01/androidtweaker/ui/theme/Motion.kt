package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.MotionDurationScale

/** The physics of the app: things that move are springs, things that change color or fade are short curves. */
object Motion {
  /** Starts at once and lands softly. */
  val smooth = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
  /** Goes a little too far and comes back. */
  val bounce = CubicBezierEasing(0.3f, 1.35f, 0.45f, 1f)

  fun <T> fade(millis: Int = 300): FiniteAnimationSpec<T> = tween(millis, easing = smooth)
  fun <T> pop(millis: Int = 420): FiniteAnimationSpec<T> = tween(millis, easing = bounce)

  /** Follows without overshoot. [stiffness] is the pull. */
  fun <T> settle(stiffness: Float = 260f): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = stiffness)
}

/** The speed of everything that Compose animates in a window. At 0 each animation is at its end at once, and no frame is drawn for it. */
class MotionSpeed(system: Float) : MotionDurationScale {
  /** What the phone asks for. */
  var system by mutableFloatStateOf(system)
  /** What the user chose in the app. */
  var enabled by mutableStateOf(true)
  override val scaleFactor get() = if (enabled) system else 0f
}

/** True when the user turned animations off, in the app or with Android's "Remove animations". */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Picks [spec] unless the user removed animations, in which case values jump. */
@Composable
@ReadOnlyComposable
fun <T> motionOrSnap(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
  if (LocalReduceMotion.current) snap() else spec
