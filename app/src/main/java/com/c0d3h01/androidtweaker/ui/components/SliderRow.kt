package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material3.SliderState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Readout
import kotlin.math.roundToInt

/**
 * Integer slider that previews while dragging (with a haptic tick per step)
 * and commits once on release, so stores are not written on every frame.
 */
@Composable
fun SliderRow(
  title: String,
  value: Int,
  range: IntRange,
  onCommit: (Int) -> Unit,
  modifier: Modifier = Modifier,
  step: Int = 1,
  enabled: Boolean = true,
  format: (Int) -> String = { it.toString() },
) {
  val haptic = rememberHaptic()
  val commit by rememberUpdatedState(onCommit)
  // The state works on 0..1; these map it to the row's integer range and step.
  val span = (range.last - range.first).coerceAtLeast(1)
  fun toInt(fraction: Float): Int =
    ((fraction * span / step).roundToInt() * step + range.first).coerceIn(range.first, range.last)
  fun toFraction(v: Int): Float = (v - range.first) / span.toFloat()
  val state = remember(range, step) {
    SliderState(value = toFraction(value), steps = (span / step - 1).coerceAtLeast(0))
  }
  var dragging by remember { mutableStateOf(false) }
  // Follow the stored value, except while the user is dragging.
  LaunchedEffect(state, value) { if (!dragging) state.value = toFraction(value) }
  val shown = toInt(state.value)
  Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
      RollingText(format(shown), Readout.small, color = MaterialTheme.colorScheme.primary)
    }
    Slider(
      state = state,
      onValueChange = { raw ->
        val next = toInt(raw)
        if (next != toInt(state.value)) haptic(HapticFeedbackType.SegmentFrequentTick)
        dragging = true
        state.value = toFraction(next)
      },
      enabled = enabled,
      onValueChangeFinished = {
        if (dragging) commit(toInt(state.value))
        dragging = false
      },
    )
  }
}
