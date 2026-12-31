package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import com.c0d3h01.androidtweaker.ui.theme.LocalHaptics
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion

/** Haptic tick that respects the user's preference. */
@Composable
fun rememberHaptic(): (HapticFeedbackType) -> Unit {
  val enabled = LocalHaptics.current
  val haptics = LocalHapticFeedback.current
  return remember(enabled, haptics) { { type -> if (enabled) haptics.performHapticFeedback(type) } }
}

@Composable
fun rememberInteraction() = remember { MutableInteractionSource() }

/** Shrinks to [pressed] of its size under a finger and springs back. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource, pressed: Float = 0.96f): Modifier {
  val down by interaction.collectIsPressedAsState()
  val scale by animateFloatAsState(if (down) pressed else 1f, if (down) Motion.fade(120) else Motion.pop(), label = "press")
  return graphicsLayer {
    scaleX = scale
    scaleY = scale
  }
}

/** The tint of the profile shows in [shape] while a finger or the focus of a keyboard is on it. */
@Composable
fun Modifier.wash(interaction: MutableInteractionSource, shape: Shape): Modifier {
  val down by interaction.collectIsPressedAsState()
  val focused by interaction.collectIsFocusedAsState()
  val tint = LocalPaint.current.tint
  val color by animateColorAsState(if (down || focused) tint else tint.copy(alpha = 0f), Motion.fade(if (down) 60 else 360), label = "wash")
  return background(color, shape)
}

/** Something to tap: it answers with the tint, and gets a little smaller when [shrink] is below 1. */
@Composable
fun Modifier.press(shape: Shape, enabled: Boolean = true, role: Role = Role.Button, shrink: Float = 1f, onClickLabel: String? = null, onClick: () -> Unit): Modifier {
  val interaction = rememberInteraction()
  val haptic = rememberHaptic()
  return (if (shrink < 1f) pressScale(interaction, shrink) else this).wash(interaction, shape)
    .clickable(interaction, indication = null, enabled = enabled, role = role, onClickLabel = onClickLabel) {
      haptic(HapticFeedbackType.ContextClick)
      onClick()
    }
}
