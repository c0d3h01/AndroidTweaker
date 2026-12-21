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
import androidx.compose.runtime.SideEffect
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
  val state = remember(range, step) {
    SliderState(
      value = value.toFloat(),
      steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
      valueRange = range.first.toFloat()..range.last.toFloat(),
    )
  }
  var dragging by remember { mutableStateOf(false) }
  // Follow the stored value, except while the user is dragging.
  LaunchedEffect(state, value) { if (!dragging) state.value = value.toFloat() }
  SideEffect {
    state.onValueChange = { raw ->
      val snapped = (((raw - range.first) / step).roundToInt() * step + range.first).toFloat()
      if (snapped.roundToInt() != state.value.roundToInt()) haptic(HapticFeedbackType.SegmentFrequentTick)
      dragging = true
      state.value = snapped
    }
    state.onValueChangeFinished = {
      if (dragging) commit(state.value.roundToInt())
      dragging = false
    }
  }
  Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
      RollingText(format(state.value.roundToInt()), Readout.small, color = MaterialTheme.colorScheme.primary)
    }
    Slider(state = state, enabled = enabled)
  }
}
