package com.c0d3h01.androidtweaker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.Motion

/**
 * Single choice as a Material 3 Expressive connected button group: the checked
 * button fills with the primary color and morphs to a full pill while its
 * neighbours keep their inner corners tight.
 */
@Composable
fun SegmentedControl(
  options: List<String>,
  selected: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val haptic = rememberHaptic()
  Row(
    modifier.fillMaxWidth().selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    options.forEachIndexed { index, label ->
      val active = index == selected
      ToggleButton(
        checked = active,
        onCheckedChange = {
          if (!active) haptic(HapticFeedbackType.SegmentTick)
          onSelect(index)
        },
        enabled = enabled,
        shapes = when (index) {
          0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
          options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
          else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
          role = Role.Tab
          this.selected = active
        },
      ) {
        Text(
          label, style = if (active) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge,
          maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/** Horizontally scrolling single-choice chips. */
@Composable
fun <T> ChoiceChips(
  options: List<T>,
  selected: T?,
  label: (T) -> String,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  /** 20 dp lines chips up with row text inside a card; use 4 dp on the page itself. */
  inset: androidx.compose.ui.unit.Dp = 20.dp,
) {
  val haptic = rememberHaptic()
  FlowRow(
    modifier.fillMaxWidth().padding(horizontal = inset),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(0.dp),
  ) {
    options.forEach { option ->
      val active = option == selected
      FilterChip(
        selected = active,
        enabled = enabled,
        onClick = {
          haptic(HapticFeedbackType.SegmentTick)
          onSelect(option)
        },
        label = { Text(label(option)) },
        leadingIcon = if (active) {
          { Icon(Icons.Rounded.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
        shape = CircleShape,
      )
    }
  }
}
