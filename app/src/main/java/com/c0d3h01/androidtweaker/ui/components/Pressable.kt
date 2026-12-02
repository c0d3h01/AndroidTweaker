package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.c0d3h01.androidtweaker.ui.theme.LocalHaptics
import com.c0d3h01.androidtweaker.ui.theme.Motion

/** Springy press-down scale driven by an interaction source. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier {
  val pressed by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) pressedScale else 1f, Motion.bouncy(), label = "press")
  return graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

/** Haptic tick that respects the user's preference. */
@Composable
fun rememberHaptic(): (HapticFeedbackType) -> Unit {
  val enabled = LocalHaptics.current
  val haptics = LocalHapticFeedback.current
  return remember(enabled, haptics) { { type -> if (enabled) haptics.performHapticFeedback(type) } }
}

@Composable
fun rememberInteraction() = remember { MutableInteractionSource() }
