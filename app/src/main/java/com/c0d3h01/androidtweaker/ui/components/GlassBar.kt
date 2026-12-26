package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.settings.BarEffect
import com.c0d3h01.androidtweaker.ui.theme.LocalBarEffect
import com.c0d3h01.androidtweaker.ui.theme.Motion
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

/** Clearance for the content and bottom actions drawn underneath the phone dock. */
internal val LocalDockClearance = staticCompositionLocalOf { 0.dp }
internal val LocalBarBackdrop = staticCompositionLocalOf<HazeState?> { null }

@Composable
internal fun Modifier.barBackdrop(state: HazeState): Modifier =
  if (LocalBarEffect.current == BarEffect.SOLID || !state.blurEnabled) this else hazeSource(state)

/** Which edge of a glass bar carries its hairline. */
enum class BarEdge { ALL, TOP, BOTTOM }

@Composable
internal fun Modifier.glassBar(state: HazeState, shape: Shape, edge: BarEdge = BarEdge.ALL): Modifier {
  val effect = LocalBarEffect.current
  val colors = MaterialTheme.colorScheme
  val surface by animateColorAsState(colors.surfaceContainerHigh, Motion.effects(), label = "barSurface")
  val outline = remember(colors) {
    Brush.linearGradient(
      listOf(colors.onSurface.copy(alpha = 0.34f), colors.primary.copy(alpha = 0.12f), colors.outline.copy(alpha = 0.28f)),
    )
  }
  val appearance = if (effect == BarEffect.SOLID) {
    Modifier.background(surface)
  } else {
    val clear = effect == BarEffect.CLEAR
    Modifier.hazeEffect(
      state,
      HazeStyle(
        backgroundColor = colors.surface,
        tint = HazeTint(surface.copy(alpha = if (clear) 0.52f else 0.90f)),
        fallbackTint = HazeTint(surface.copy(alpha = if (clear) 0.86f else 0.98f)),
        blurRadius = if (clear) 20.dp else 30.dp,
        noiseFactor = if (clear) 0.012f else 0.06f,
      ),
    ) {
      // Blurs a smaller copy. The blur hides the difference, and it runs for every scrolled frame.
      inputScale = HazeInputScale.Auto
    }
  }
  val bar = clip(shape).then(appearance)
  return when (edge) {
    BarEdge.ALL -> bar.border(1.dp, outline, shape)
    else -> bar.drawWithContent {
      drawContent()
      val y = if (edge == BarEdge.TOP) 0.5f else size.height - 0.5f
      drawLine(outline, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
    }
  }
}
