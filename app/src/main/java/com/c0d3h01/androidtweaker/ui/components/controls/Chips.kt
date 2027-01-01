package com.c0d3h01.androidtweaker.ui.components.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

/** All values of an option at once, so that one tap changes it. [title] is for screen readers. */
@Composable
fun <T> Chips(title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
  ChipLines(modifier.selectableGroup().semantics { contentDescription = title }) {
    options.forEach { option ->
      val interaction = rememberInteraction()
      val haptic = rememberHaptic()
      Chip(
        label(option), option == selected, enabled,
        Modifier.pressScale(interaction, 0.94f).selectable(option == selected, interaction, indication = null, enabled = enabled, role = Role.RadioButton) {
          haptic(HapticFeedbackType.SegmentTick)
          if (option != selected) onSelect(option)
        },
      )
    }
  }

/** Options of which any number can be on. */
@Composable
fun <T> CheckChips(title: String, options: List<T>, chosen: (T) -> Boolean, label: @Composable (T) -> String, onChange: (T, Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
  ChipLines(modifier.semantics { contentDescription = title }) {
    options.forEach { option ->
      val interaction = rememberInteraction()
      val haptic = rememberHaptic()
      Chip(
        label(option), chosen(option), enabled,
        Modifier.pressScale(interaction, 0.94f).toggleable(chosen(option), interaction, indication = null, enabled = enabled, role = Role.Checkbox) {
          haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
          onChange(option, it)
        },
      )
    }
  }

/** The chip is 40 dp high, and 44 to a finger. */
@Composable
private fun Chip(text: String, on: Boolean, enabled: Boolean, modifier: Modifier) {
  val paint = LocalPaint.current
  val fill by animateColorAsState(if (on) paint.mode.text else paint.soft, Motion.fade(), label = "chipFill")
  val ink by animateColorAsState(if (on) paint.onInk else paint.ink, Motion.fade(), label = "chipInk")
  Box(
    modifier.padding(vertical = 2.dp).clip(petal(18.dp, 6.dp)).background(fill).heightIn(min = 40.dp).padding(horizontal = 9.dp).alpha(if (enabled) 1f else OFF),
    contentAlignment = Alignment.Center,
  ) { Text(text, style = Type.value.copy(fontWeight = Type.row.fontWeight), color = ink) }
}

/** Puts chips in as few lines as they need. Each line but a last short one is filled. */
@Composable
private fun ChipLines(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier.fillMaxWidth().padding(bottom = 2.dp)) { chips, constraints ->
  val gap = 5.dp.roundToPx()
  val room = constraints.maxWidth
  val lines = mutableListOf<MutableList<Pair<Measurable, Int>>>()
  var used = 0
  chips.forEach { chip ->
    val wide = chip.maxIntrinsicWidth(Constraints.Infinity).coerceAtMost(room)
    if (lines.isEmpty() || used + gap + wide > room) {
      lines += mutableListOf(chip to wide)
      used = wide
    } else {
      lines.last() += chip to wide
      used += gap + wide
    }
  }
  val placed = lines.mapIndexed { index, line ->
    val left = room - line.sumOf { it.second } - gap * (line.size - 1)
    val extra = if (index == 0 || index < lines.lastIndex) left / line.size else 0
    line.map { (chip, wide) -> chip.measure(Constraints(minWidth = wide + extra, maxWidth = wide + extra)) }
  }
  layout(room, placed.sumOf { line -> line.maxOf { it.height } }) {
    var y = 0
    placed.forEach { line ->
      var x = 0
      line.forEach {
        it.placeRelative(x, y)
        x += it.width + gap
      }
      y += line.maxOf { it.height }
    }
  }
}
