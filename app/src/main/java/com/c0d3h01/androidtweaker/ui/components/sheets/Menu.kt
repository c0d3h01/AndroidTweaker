package com.c0d3h01.androidtweaker.ui.components.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.components.controls.MenuItem
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.motionOrSnap
import com.c0d3h01.androidtweaker.ui.theme.petal
import kotlinx.coroutines.launch

/** Where a menu opens from, in pixels of the stage. */
internal data class Anchor(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Options under the word that they change. The chosen one has a check. */
@Composable
internal fun <T> Menu(anchor: Anchor, options: List<T>, chosen: T?, label: @Composable (T) -> String, hover: T?, onPlaced: (T, Anchor) -> Unit, onPick: (T) -> Unit, onDismiss: () -> Unit) = OnStage {
  val scope = rememberCoroutineScope()
  val dismiss by rememberUpdatedState(onDismiss)
  val shown = remember { Animatable(0f) }
  val open = motionOrSnap<Float>(Motion.pop())
  val shut = motionOrSnap<Float>(Motion.fade(160))
  LaunchedEffect(Unit) { shown.animateTo(1f, open) }
  fun close(then: () -> Unit = {}) {
    scope.launch {
      shown.animateTo(0f, shut)
      dismiss()
    }
    then()
  }
  BackHandler { close() }
  Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { close() }.clearAndSetSemantics {})
  val paint = LocalPaint.current
  MenuPlace(anchor) { origin ->
    val shape = petal(22.dp, 7.dp)
    Column(
      Modifier
        .graphicsLayer {
          transformOrigin = origin()
          alpha = (shown.value * 2f).coerceIn(0f, 1f)
          scaleX = 0.4f + 0.6f * shown.value
          scaleY = scaleX
        }
        .shadow(if (paint.dark) 0.dp else 18.dp, shape, ambientColor = paint.ink.copy(alpha = 0.4f), spotColor = paint.ink.copy(alpha = 0.4f))
        .clip(shape).background(paint.pop).verticalScroll(rememberScrollState()).padding(5.dp),
    ) {
      options.forEach { option ->
        MenuItem(label(option), chosen?.let { it == option }, option == hover, { onPlaced(option, it) }) { close { onPick(option) } }
      }
    }
  }
}

/** Below the anchor if there is room, else above it, and always inside the screen. */
@Composable
private fun MenuPlace(anchor: Anchor, content: @Composable (origin: () -> TransformOrigin) -> Unit) {
  var origin by remember { mutableStateOf(TransformOrigin(1f, 0f)) }
  Layout({ Box { content { origin } } }, Modifier.fillMaxSize()) { measurables, constraints ->
    val edge = 12.dp.roundToPx()
    val gap = 6.dp.roundToPx()
    val below = constraints.maxHeight - anchor.bottom.toInt() - gap - 40.dp.roundToPx()
    val above = anchor.top.toInt() - gap - 40.dp.roundToPx()
    val wide = constraints.maxWidth - 2 * edge
    val menu = measurables.single().measure(
      Constraints(minWidth = minOf(150.dp.roundToPx(), wide), maxWidth = minOf(290.dp.roundToPx(), wide), maxHeight = maxOf(below, above).coerceAtLeast(120.dp.roundToPx())),
    )
    val down = menu.height <= below || below >= above
    // The menu grows from the side of the word that has more room.
    val toRight = anchor.left + menu.width <= constraints.maxWidth - edge && anchor.left < constraints.maxWidth - anchor.right
    val x = (if (toRight) anchor.left.toInt() else anchor.right.toInt() - menu.width).coerceIn(edge, maxOf(edge, constraints.maxWidth - edge - menu.width))
    val y = if (down) anchor.bottom.toInt() + gap else anchor.top.toInt() - gap - menu.height
    origin = TransformOrigin(if (toRight) 0f else 1f, if (down) 0f else 1f)
    layout(constraints.maxWidth, constraints.maxHeight) { menu.place(x, y.coerceAtLeast(edge)) }
  }
}
