package com.c0d3h01.androidtweaker.ui.components.rows

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.c0d3h01.androidtweaker.ui.components.Icons
import com.c0d3h01.androidtweaker.ui.components.LocalLocked
import com.c0d3h01.androidtweaker.ui.components.controls.DrawnCheck
import com.c0d3h01.androidtweaker.ui.components.controls.OFF
import com.c0d3h01.androidtweaker.ui.components.controls.PetalWord
import com.c0d3h01.androidtweaker.ui.components.controls.SeedCheck
import com.c0d3h01.androidtweaker.ui.components.controls.SeedSwitch
import com.c0d3h01.androidtweaker.ui.components.controls.Spinner
import com.c0d3h01.androidtweaker.ui.components.controls.WordButton
import com.c0d3h01.androidtweaker.ui.components.controls.anchor
import com.c0d3h01.androidtweaker.ui.components.controls.press
import com.c0d3h01.androidtweaker.ui.components.controls.rememberHaptic
import com.c0d3h01.androidtweaker.ui.components.controls.rememberInteraction
import com.c0d3h01.androidtweaker.ui.components.controls.rememberPicker
import com.c0d3h01.androidtweaker.ui.components.controls.wash
import com.c0d3h01.androidtweaker.ui.components.faded
import com.c0d3h01.androidtweaker.ui.theme.LocalPaint
import com.c0d3h01.androidtweaker.ui.theme.Motion
import com.c0d3h01.androidtweaker.ui.theme.Type
import com.c0d3h01.androidtweaker.ui.theme.petal
import com.c0d3h01.androidtweaker.ui.theme.upTo

/**
 * The first gets the room that the second leaves, and the second at most [most] of the line, so a long
 * value never pushes its name away. With large text it may take more, so that no word is cut in two.
 */
@Composable
internal fun Ends(modifier: Modifier, most: Float = 0.56f, start: @Composable () -> Unit, end: @Composable () -> Unit) =
  Layout({ Box { start() }; Box { end() } }, modifier) { (a, b), constraints ->
    val loose = constraints.copy(minWidth = 0, minHeight = 0)
    val gap = 14.dp.roundToPx()
    val room = (constraints.maxWidth - gap).coerceAtLeast(0)
    val word = minOf(b.minIntrinsicWidth(Constraints.Infinity), room - a.minIntrinsicWidth(Constraints.Infinity))
    val second = b.measure(loose.copy(maxWidth = maxOf((room * most).toInt(), word)))
    val first = a.measure(loose.copy(maxWidth = (constraints.maxWidth - second.width - gap).coerceAtLeast(0)))
    val height = maxOf(first.height, second.height, constraints.minHeight)
    layout(constraints.maxWidth, height) {
      first.placeRelative(0, (height - first.height) / 2)
      second.placeRelative(constraints.maxWidth - second.width, (height - second.height) / 2)
    }
  }

private val RowShape = petal(16.dp, 5.dp)

/** The frame of every row: it reaches 8 dp past the text on both sides, which shows only while it is pressed. */
@Composable
private fun RowFrame(modifier: Modifier, enabled: Boolean, icon: ImageVector?, lead: (@Composable () -> Unit)?, least: Dp = 46.dp, content: @Composable RowScope.() -> Unit) =
  Row(
    modifier.fillMaxWidth().heightIn(min = least).padding(horizontal = 8.dp, vertical = if (least < 46.dp) 3.dp else 6.dp).alpha(faded(enabled)),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
  ) {
    lead?.invoke()
    if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = LocalPaint.current.mode.text)
    content()
  }

@Composable
private fun RowText(title: String, description: String?, color: Color = Color.Unspecified, strong: Boolean = false, second: Color = LocalPaint.current.ink2) = Column {
  val locked = LocalLocked.current
  Text(title, style = if (strong && !locked) Type.strong else Type.row, color = if (locked) LocalPaint.current.ink2 else color)
  if (description != null) Text(description, style = Type.second, color = second)
}

/** Moves a list of rows out by the 8 dp that [RowFrame] adds. */
internal fun Modifier.rowOut(out: Dp = 8.dp) = layout { measurable, constraints ->
  val extra = out.roundToPx()
  val width = constraints.maxWidth + 2 * extra
  val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
  layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-extra, 0) }
}

/** Moves something [up], closer to the row it belongs to. */
internal fun Modifier.pullUp(up: Dp) = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints)
  layout(placeable.width, (placeable.height - up.roundToPx()).coerceAtLeast(0)) { placeable.placeRelative(0, -up.roundToPx()) }
}

/** A row that opens something. An [accent] value or a [colored] description is a state worth seeing. */
@Composable
fun NavRow(
  title: String, modifier: Modifier = Modifier, description: String? = null, value: String? = null, accent: Boolean = false,
  colored: Boolean = false,
  icon: ImageVector? = null, lead: (@Composable () -> Unit)? = null, enabled: Boolean = true, arrow: Boolean = true,
  busy: Boolean = false, onClick: () -> Unit,
) {
  val paint = LocalPaint.current
  RowFrame(modifier.rowOut().press(RowShape, enabled && !busy, onClick = onClick), enabled, icon, lead) {
    Ends(
      Modifier.weight(1f), start = { RowText(title, description, second = if (colored) paint.mode.text else paint.ink2) },
      end = {
        if (value != null) Text(value, style = if (accent) Type.strong else Type.body, color = if (accent) paint.mode.text else paint.ink2, textAlign = TextAlign.End)
      },
    )
    if (busy) Spinner() else if (arrow) Icon(Icons.Right, null, Modifier.size(14.dp), tint = paint.ink3)
  }
}

/** A name and what there is to say about it. */
@Composable
fun PlainRow(title: String, description: String, lead: @Composable () -> Unit) =
  RowFrame(Modifier.rowOut().semantics(mergeDescendants = true) {}, true, null, lead) { RowText(title, description) }

/** A name and its value. Many of them stand close to each other. */
@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier, color: Color? = null, description: String? = null, icon: ImageVector? = null, tint: Color = LocalPaint.current.mode.text) =
  RowFrame(modifier.rowOut().semantics(mergeDescendants = true) {}, true, null, icon?.let { { Icon(it, null, Modifier.size(20.dp), tint = tint) } }, if (description == null) 36.dp else 46.dp) {
    Ends(Modifier.weight(1f), start = { RowText(label, description) }, end = { Text(value, style = Type.body, color = color ?: LocalPaint.current.ink2, textAlign = TextAlign.End) })
  }

/** Runs something. While it is [running], seeds turn at the end and it can't start twice; when it is [done], a check mark stands there. */
@Composable
fun ActionRow(title: String, modifier: Modifier = Modifier, description: String? = null, icon: ImageVector? = null, danger: Boolean = false, running: Boolean = false, done: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
  val paint = LocalPaint.current
  RowFrame(modifier.rowOut().press(RowShape, enabled && !running, onClick = onClick), enabled || running, icon, null) {
    Box(Modifier.weight(1f)) { RowText(title, description, if (danger) paint.bad else paint.mode.text, strong = !danger) }
    if (running) Spinner() else if (done) DrawnCheck()
  }
}

@Composable
fun SwitchRow(
  title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
  description: String? = null, icon: ImageVector? = null, enabled: Boolean = true, tight: Boolean = false,
) {
  val locked = LocalLocked.current
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).toggleable(checked && !locked, interaction, indication = null, enabled = enabled, role = Role.Switch) {
      haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
      onChange(it)
    },
    enabled, icon, null, if (tight) 44.dp else 46.dp,
  ) {
    Box(Modifier.weight(1f)) { RowText(title, description) }
    SeedSwitch(checked && !locked, Modifier.alpha(if (locked) OFF else 1f))
  }
}

@Composable
fun CheckRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null, lead: (@Composable () -> Unit)? = null) {
  val haptic = rememberHaptic()
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).toggleable(checked, interaction, indication = null, role = Role.Checkbox) {
      haptic(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
      onChange(it)
    },
    true, null, lead,
  ) {
    Box(Modifier.weight(1f)) { RowText(title, description) }
    SeedCheck(checked)
  }
}

/** An option with several values: its value opens a menu, and so does the rest of the row. */
@Composable
fun <T> ChoiceRow(
  title: String, options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
  description: String? = null, icon: ImageVector? = null, enabled: Boolean = true,
) {
  val picker = rememberPicker(options, selected, label, onSelect)
  val interaction = rememberInteraction()
  RowFrame(
    modifier.rowOut().wash(interaction, RowShape).clickable(interaction, indication = null, enabled = enabled, role = Role.DropdownList) { picker.show() },
    enabled, icon, null,
  ) {
    Ends(
      Modifier.weight(1f), start = { RowText(title, description) },
      end = { PetalWord(label(selected), Modifier.then(picker.anchor(enabled)), Type.strong.upTo(1.4f), 32.dp, 11.dp, petal(16.dp, 5.dp)) },
    )
  }
}

/** Shows rows that depend on another one: they grow out of it. */
@Composable
fun Reveal(visible: Boolean, content: @Composable ColumnScope.() -> Unit) =
  AnimatedVisibility(visible, enter = fadeIn(Motion.fade()) + expandVertically(Motion.fade(380)), exit = fadeOut(Motion.fade(200)) + shrinkVertically(Motion.fade(380))) { Column(content = content) }

/** Nothing to show, and what to do about it. */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String? = null, action: String? = null, onAction: () -> Unit = {}) {
  val paint = LocalPaint.current
  Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(icon, null, Modifier.size(26.dp), tint = paint.mode.text)
    Text(title, Modifier.padding(top = 8.dp), style = Type.name, textAlign = TextAlign.Center)
    if (body != null) Text(body, Modifier.padding(top = 3.dp), style = Type.value.copy(fontSize = 14.5.sp, lineHeight = 19.4.sp), color = paint.ink2, textAlign = TextAlign.Center)
    if (action != null) WordButton(action, Modifier.padding(top = 4.dp), onClick = onAction)
  }
}
