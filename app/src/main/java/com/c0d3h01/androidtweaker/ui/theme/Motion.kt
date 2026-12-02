package com.c0d3h01.androidtweaker.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/** Spring tokens: everything moves physically, nothing uses linear tweens. */
object Motion {
  fun <T> spatial(): SpringSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)
  fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.9f, stiffness = 1400f)
  fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
  fun <T> effects(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
  fun <T> gauge(): SpringSpec<T> = spring(dampingRatio = 0.75f, stiffness = 60f)

  val offset: SpringSpec<IntOffset> = spring(dampingRatio = 0.85f, stiffness = 500f)
  val size: SpringSpec<IntSize> = spring(dampingRatio = 0.9f, stiffness = 600f)
}
