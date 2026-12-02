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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion

/** The standard grouped surface. Clickable cards get a spring press and haptic tick. */
@Composable
fun AppCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  container: Color = MaterialTheme.colorScheme.surfaceContainer,
  contentPadding: PaddingValues = PaddingValues(20.dp),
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
      modifier = modifier.fillMaxWidth().pressScale(interaction, 0.98f).animateContentSize(Motion.size),
      shape = MaterialTheme.shapes.large,
      colors = colors,
      interactionSource = interaction,
      content = inner,
    )
  } else {
    Card(
      modifier = modifier.fillMaxWidth().animateContentSize(Motion.size),
      shape = MaterialTheme.shapes.large,
      colors = colors,
      content = inner,
    )
  }
}
