package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * The standard grouped surface. Depth comes from the surface-container ladder, not
 * shadows; clickable cards squish on a spring and tick a haptic.
 */
@Composable
fun AppCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  container: Color = MaterialTheme.colorScheme.surfaceContainer,
  contentPadding: PaddingValues = PaddingValues(20.dp),
  shape: Shape = MaterialTheme.shapes.large,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = CardDefaults.cardColors(containerColor = container)
  val inner: @Composable ColumnScope.() -> Unit = {
    Column(Modifier.fillMaxWidth().padding(contentPadding), content = content)
  }
  if (onClick != null) {
    val interaction = rememberInteraction()
    val haptic = rememberHaptic()
    Card(
      onClick = {
        haptic(HapticFeedbackType.ContextClick)
        onClick()
      },
      modifier = modifier.fillMaxWidth().pressScale(interaction, 0.97f).animateContentSize(Motion.size),
      shape = shape,
      colors = colors,
      interactionSource = interaction,
      content = inner,
    )
  } else {
    Card(
      modifier = modifier.fillMaxWidth().animateContentSize(Motion.size),
      shape = shape,
      colors = colors,
      content = inner,
    )
  }
}
