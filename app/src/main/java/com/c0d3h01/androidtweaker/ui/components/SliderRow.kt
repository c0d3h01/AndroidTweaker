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
import androidx.compose.runtime.mutableFloatStateOf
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
  var dragging by remember { mutableFloatStateOf(Float.NaN) }
  val shown = if (dragging.isNaN()) value else dragging.roundToInt()
  Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
      RollingText(format(shown), Readout.small, color = MaterialTheme.colorScheme.primary)
    }
    Slider(
      value = if (dragging.isNaN()) value.toFloat() else dragging,
      onValueChange = { raw ->
        val snapped = (((raw - range.first) / step).roundToInt() * step + range.first).toFloat()
        if (snapped.roundToInt() != shown) haptic(HapticFeedbackType.SegmentFrequentTick)
        dragging = snapped
      },
      onValueChangeFinished = {
        if (!dragging.isNaN()) onCommit(dragging.roundToInt())
        dragging = Float.NaN
      },
      valueRange = range.first.toFloat()..range.last.toFloat(),
      steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
      enabled = enabled,
    )
  }
}
