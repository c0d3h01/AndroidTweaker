package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.ui.components.controls.DrawnCheck
import com.c0d3h01.androidtweaker.ui.components.controls.OFF
import com.c0d3h01.androidtweaker.ui.components.controls.SeedCheck
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.flower.Glyph
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

private val GAP = 6.dp
private val CellShape = petal(20.dp, 6.dp)

/** Small tiles side by side: two in a row on a phone, three where there is room, one when the text is large. */
@Composable
fun <T> CellGrid(items: List<T>, modifier: Modifier = Modifier, cell: @Composable (T, Modifier) -> Unit) =
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val columns = (maxWidth / (140.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, if (maxWidth >= 560.dp) 3 else 2)
    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
      items.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
          row.forEach { cell(it, Modifier.weight(1f).fillMaxHeight()) }
          // The last of an odd number takes the whole line of two.
          if (columns > 2) repeat(columns - row.size) { Box(Modifier.weight(1f)) }
        }
      }
    }
  }

/** The ground of a tile. It answers a finger with its size, and wears the tint while it is [on]. */
@Composable
private fun Modifier.tile(on: Boolean, enabled: Boolean, role: Role, onClick: () -> Unit): Modifier {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  val fill by animateColorAsState(if (on) paint.tint else paint.soft, Motion.fade(400), label = "tile")
  return pressScale(interaction, 0.97f).clip(CellShape).background(fill)
    .clickable(interaction, indication = null, enabled = enabled, role = role) {
      haptic(HapticFeedbackType.ContextClick)
      onClick()
    }
}

/** One page or switch as a tile: its pattern, its name and its [state]. The pattern has color while it is [on]. */
@Composable
fun Cell(title: String, state: String, shape: BloomShape, on: Boolean, modifier: Modifier = Modifier, role: Role = Role.Button, onClick: () -> Unit) = Row(
  modifier.tile(on, true, role, onClick).heightIn(min = 52.dp).padding(horizontal = 9.dp, vertical = 6.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
) {
  Glyph(shape, on, 28.dp)
  Column(Modifier.weight(1f)) {
    Text(title, style = Type.action.copy(lineHeight = Type.action.fontSize * 1.2f))
    Text(state, style = Type.second, color = LocalPaint.current.ink2)
  }
}

/** A choice as a tile: the name above and the value below, which opens the menu. [changed]: not as it came. */
@Composable
fun <T> PickCell(
  title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
  changed: Boolean = false, enabled: Boolean = true,
) {
  val picker = rememberPicker(options, selected, label, onSelect)
  TextCell(title, label(selected), modifier.then(picker.anchor(enabled)), changed, enabled, Role.DropdownList) { picker.show() }
}

/** A name above its value. */
@Composable
fun TextCell(title: String, value: String, modifier: Modifier = Modifier, changed: Boolean = false, enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit) {
  val paint = LocalPaint.current
  Column(
    modifier.tile(changed && enabled, enabled, role, onClick).heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 6.dp).alpha(if (enabled) 1f else OFF),
    Arrangement.Center,
  ) {
    Text(title, style = Type.second, color = paint.ink2)
    Text(value, style = Type.strong, color = if (changed && enabled) paint.mode.text else paint.ink)
  }
}

/** One of several things that can be on together: its name and its [value]. */
@Composable
fun CheckCell(title: String, value: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
  val paint = LocalPaint.current
  Row(
    modifier.tile(checked, true, Role.Checkbox) { onChange(!checked) }.semantics { toggleableState = ToggleableState(checked) }
      .heightIn(min = 50.dp).padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = Type.second, color = paint.ink2)
      Text(value, style = Type.strong, color = if (checked) paint.mode.text else paint.ink)
    }
    SeedCheck(checked)
  }
}

/** Something to do, or a page to open, as a tile. While it is [running] it can't start twice. */
@Composable
fun ActionCell(
  title: String, modifier: Modifier = Modifier, note: String? = null, plain: Boolean = false, danger: Boolean = false, running: Boolean = false, done: Boolean = false,
  enabled: Boolean = true, onClick: () -> Unit,
) {
  val paint = LocalPaint.current
  Row(
    modifier.tile(false, enabled && !running, Role.Button, onClick).heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 5.dp).alpha(if (enabled || running) 1f else OFF),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Column(Modifier.weight(1f)) {
      Text(title, style = Type.action, color = if (danger) paint.bad else if (plain || !enabled) paint.ink else paint.mode.text)
      if (note != null) Text(note, style = Type.second, color = paint.ink2)
    }
    if (running) Spinner(size = 18.dp) else if (done) DrawnCheck(size = 18.dp)
  }
}
