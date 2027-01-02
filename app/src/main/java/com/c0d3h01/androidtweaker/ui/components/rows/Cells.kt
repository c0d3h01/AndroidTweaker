package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.R
import com.c0d3h01.androidtweaker.domain.pattern.BloomShape
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LOCKED
import com.c0d3h01.androidtweaker.ui.components.LocalLocked
import com.c0d3h01.androidtweaker.ui.components.NeedLine
import com.c0d3h01.androidtweaker.ui.components.controls.DrawnCheck
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.pressScale
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.faded
import com.c0d3h01.androidtweaker.ui.components.flower.Glyph
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal

private val GAP = 6.dp
private val CellShape = petal(20.dp, 6.dp)

/**
 * Small tiles side by side: two in a row on a phone, three where there is room, one when the text is large.
 * With [fill], the last of an odd number takes the whole line. With [dense], a phone shows three.
 */
@Composable
fun <T> CellGrid(items: List<T>, modifier: Modifier = Modifier, fill: Boolean = true, dense: Boolean = false, cell: @Composable (T, Modifier) -> Unit) =
  BoxWithConstraints(modifier.fillMaxWidth()) {
    val columns = (maxWidth / ((if (dense) 100.dp else 140.dp) * LocalDensity.current.fontScale)).toInt().coerceIn(1, if (dense || maxWidth >= 560.dp) 3 else 2)
    Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
      items.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
          row.forEach { cell(it, Modifier.weight(1f).fillMaxHeight()) }
          if (columns > 2 || !fill) repeat(columns - row.size) { Box(Modifier.weight(1f)) }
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

/**
 * One page or switch as a tile: its pattern, its name and its [state]. The pattern has color while it is [on].
 * With [locked], the tile is faded and the [state] says what it needs.
 */
@Composable
fun Cell(title: String, state: String, shape: BloomShape, on: Boolean, modifier: Modifier = Modifier, role: Role = Role.Button, locked: Boolean = false, onClick: () -> Unit) = Row(
  modifier.tile(on, true, role, onClick).heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
  verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
) {
  val fade = if (locked) Modifier.alpha(LOCKED) else Modifier
  Box(fade) { Glyph(shape, on, 28.dp) }
  Column(Modifier.weight(1f)) {
    Text(title, fade, style = Type.action.copy(fontSize = 15.sp, lineHeight = 18.sp, letterSpacing = (-0.012f).em))
    if (locked) NeedLine(state) else Text(state, style = Type.second.copy(lineHeight = 16.2.sp), color = LocalPaint.current.ink2, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
  val locked = LocalLocked.current
  val hot = changed && enabled && !locked
  Column(
    modifier.tile(hot, enabled, role, onClick).heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 6.dp).alpha(faded(enabled)),
    Arrangement.Center,
  ) {
    Text(title, style = Type.second.copy(lineHeight = 16.2.sp), color = paint.ink2)
    Text(value, style = Type.strong.copy(lineHeight = 19.4.sp), color = if (locked) paint.ink2 else if (hot) paint.mode.text else paint.ink)
  }
}

/** One of several things that can be on together: its name and its [value], or a lock without one. It is filled while it is on. */
@Composable
fun CheckCell(title: String, value: String?, checked: Boolean, modifier: Modifier = Modifier, unit: String = "", onChange: (Boolean) -> Unit) {
  val paint = LocalPaint.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  val fill by animateColorAsState(if (checked) paint.solid else paint.soft, Motion.fade(), label = "check")
  val ink by animateColorAsState(if (checked) Color.White else paint.ink, Motion.fade(), label = "checkInk")
  val quiet = if (checked) Color.White else paint.ink2
  Column(
    modifier.pressScale(interaction, 0.97f).clip(petal(18.dp, 6.dp)).background(fill)
      .toggleable(checked, interaction, indication = null, role = Role.Checkbox) {
        haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onChange(it)
      }.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 5.dp),
    Arrangement.Center,
  ) {
    Text(title, style = Type.second.copy(lineHeight = 15.6.sp, letterSpacing = (-0.02f).em), color = quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (value == null) Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) { Icon(Icons.Lock, stringResource(R.string.needs_access), Modifier.size(14.dp), tint = quiet) }
    else Text(
      buildAnnotatedString {
        append(value)
        if (unit.isNotEmpty()) withStyle(SpanStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)) { append(if (unit.length > 1) "\u00A0$unit" else unit) }
      },
      style = Type.strong, color = ink,
    )
  }
}

/** Something to do, or a page to open, as a tile. Its [note] stands behind it, or below it without the room. */
@Composable
fun ActionCell(
  title: String, modifier: Modifier = Modifier, note: String? = null, plain: Boolean = false, danger: Boolean = false, running: Boolean = false, done: Boolean = false,
  enabled: Boolean = true, locked: Boolean = false, onClick: () -> Unit,
) {
  val paint = LocalPaint.current
  Row(
    modifier.tile(false, enabled && !running, Role.Button, onClick).heightIn(min = 46.dp).padding(horizontal = 12.dp, vertical = 5.dp).alpha(faded(enabled || running)),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Beside(Modifier.weight(1f)) {
      Text(title, style = Type.action.copy(fontWeight = Type.row.fontWeight), color = if (locked) paint.ink2 else if (danger) paint.bad else if (plain || !enabled) paint.ink else paint.mode.text)
      if (note != null) Text(note, style = Type.second, color = paint.ink2)
    }
    if (running) Spinner(size = 18.dp) else if (done) DrawnCheck(size = 18.dp)
  }
}

/** A name with its note at the end of the line, or below it where both don't fit. */
@Composable
private fun Beside(modifier: Modifier, content: @Composable () -> Unit) = Layout(content, modifier) { parts, constraints ->
  val placed = parts.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
  val stacked = placed.sumOf { it.width } + 6.dp.roundToPx() > constraints.maxWidth
  val height = maxOf(constraints.minHeight, if (stacked) placed.sumOf { it.height } else placed.maxOf { it.height })
  layout(constraints.maxWidth, height) {
    var y = 0
    placed.forEachIndexed { i, part ->
      if (stacked) part.placeRelative(0, y) else part.placeRelative(if (i == 0) 0 else constraints.maxWidth - part.width, (height - part.height) / 2)
      y += part.height
    }
  }
}
