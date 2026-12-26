package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalReduceMotion

/** Live indicator: a dot with an expanding halo (a still dot when animations are off). */
@Composable
fun PulsingDot(color: Color, size: Dp = 8.dp) {
  if (LocalReduceMotion.current) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
    return
  }
  // A few pulses draw the eye. Without an end they would redraw the screen for as long as it is open.
  val pulse = remember { Animatable(1f) }
  LaunchedEffect(color) {
    repeat(3) {
      pulse.snapTo(0f)
      pulse.animateTo(1f, tween(1200))
    }
  }
  Box(Modifier.size(size), contentAlignment = Alignment.Center) {
    Box(Modifier.size(size).graphicsLayer { scaleX = 1f + 1.4f * pulse.value; scaleY = scaleX; alpha = 0.5f * (1f - pulse.value) }.clip(CircleShape).background(color))
    Box(Modifier.size(size).clip(CircleShape).background(color))
  }
}

/** Loading placeholder block with a breathing shimmer. */
@Composable
fun Skeleton(modifier: Modifier = Modifier, height: Dp = 16.dp) {
  val t = rememberInfiniteTransition(label = "skeleton")
  val breath = t.animateFloat(0.35f, 0.75f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha")
  Box(modifier.fillMaxWidth().height(height).graphicsLayer { alpha = breath.value }.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

/** Friendly empty/error state with an optional action. */
@Composable
fun EmptyState(
  icon: ImageVector,
  title: String,
  modifier: Modifier = Modifier,
  body: String? = null,
  action: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    ShapedIcon(icon, shape = Silhouette.SoftBurst, size = 88.dp, iconSize = 36.dp)
    Spacer(Modifier.height(20.dp))
    Text(title, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
    if (body != null) {
      Spacer(Modifier.height(6.dp))
      Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
    if (action != null && onAction != null) {
      Spacer(Modifier.height(16.dp))
      FilledTonalButton(onClick = onAction) { Text(action) }
    }
  }
}

/** Two equal buttons side by side. */
@Composable
fun ButtonPair(
  primary: String,
  onPrimary: () -> Unit,
  secondary: String,
  onSecondary: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    FilledTonalButton(onClick = onSecondary, enabled = enabled, modifier = Modifier.weight(1f)) { Text(secondary, maxLines = 1) }
    Button(onClick = onPrimary, enabled = enabled, modifier = Modifier.weight(1f)) { Text(primary, maxLines = 1) }
  }
}

@Composable
fun HSpace(width: Dp) = Spacer(Modifier.width(width))

@Composable
fun VSpace(height: Dp) = Spacer(Modifier.height(height))
